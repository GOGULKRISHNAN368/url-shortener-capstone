package com.gogul.urlshortener.controller;

import com.gogul.urlshortener.service.*;
import com.gogul.urlshortener.dto.CreateLinkResponse;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.redis.core.*;
import org.flywaydb.core.Flyway;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="SHORTLY_SQL_FIXTURE",matches="yes")
class WorkspaceDatabaseTest {
    private final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:postgresql://127.0.0.1:15438/shortly_test","postgres","temporary_fixture_only"));
    private final Jwt owner=Jwt.withTokenValue("fixture").header("alg","RS256").subject("1").build();
    private final Jwt other=Jwt.withTokenValue("other").header("alg","RS256").subject("2").build();

    @BeforeEach void prepare() {
        Flyway.configure().dataSource(db.getDataSource()).load().migrate();

        db.update("INSERT INTO users(id,google_id,name,email) VALUES (1,'a','A','a@example.invalid'),(2,'b','B','b@example.invalid') ON CONFLICT DO NOTHING");
        db.update("INSERT INTO urls(id,user_id,short_code,original_url) VALUES (3,1,'OnlyA','https://example.invalid') ON CONFLICT DO NOTHING");
    }

    @Test void concurrentWorkersShareAHighWaterMark() {
        var first=new SnowflakeIdGenerator(db,1);
        var second=new SnowflakeIdGenerator(db,1);
        var ids=java.util.stream.IntStream.range(0,32).parallel()
                .mapToLong(n->(n%2==0?first:second).nextId()).distinct().count();
        assertThat(ids).isEqualTo(32);
    }

    @Test void ownerChangesAndTombstonesReserveCodes() {
        var repo=new com.gogul.urlshortener.repository.UrlRepository(db);
        db.update("INSERT INTO urls(id,user_id,short_code,original_url) VALUES (8,1,'changeMe','https://example.invalid')");
        assertThatThrownBy(()->repo.change(2,"changeMe",null)).isInstanceOf(ResponseStatusException.class);
        assertThat(repo.change(1,"changeMe","https://example.invalid/new")).isEqualTo(1);
        assertThat(db.queryForObject("SELECT original_url FROM redirect_access.urls WHERE id=8",String.class))
                .endsWith("/new");
        assertThat(repo.change(1,"changeMe",null)).isEqualTo(2);
        assertThat(repo.findByShortCode("changeMe")).isPresent();
        assertThat(db.queryForObject("SELECT count(*) FROM redirect_access.urls WHERE id=8",Long.class)).isZero();
        assertThat(db.queryForObject("SELECT payload->>'type' FROM link_outbox WHERE payload->>'id'='8' ORDER BY revision DESC LIMIT 1",String.class)).isEqualTo("LinkDeleted");
    }

    @Test void campaignMembersMustBelongToCaller() {
        var c=new CampaignController(db);
        long id=c.create(owner,Map.of("name","Test")).get("id");
        c.assign(owner,id,"OnlyA");
        assertThat(c.members(owner,id,0)).hasSize(1);
        assertThat(c.members(other,id,0)).isEmpty();
        assertThat(c.compare(owner)).hasSize(1);
        long theirs=c.create(other,Map.of("name","Other")).get("id");
        assertThatThrownBy(()->c.assign(other,theirs,"OnlyA")).isInstanceOf(ResponseStatusException.class);
    }

    @Test void csvRetriesAreIdempotentAndOwnerScoped() throws Exception {
        var c=new ImportController(db);
        var id=UUID.randomUUID();
        var file=new MockMultipartFile("file","url\nhttps://example.invalid".getBytes());
        c.upload(owner,file,id);
        c.upload(owner,file,id);
        assertThat(c.jobs(owner)).hasSize(1);
        assertThat(c.jobs(other)).isEmpty();
        var links=mock(LinkService.class);
        when(links.createLink(anyString(),eq(1L),anyString())).thenReturn(
            new CreateLinkResponse(3,"https://example.invalid","OnlyA","https://short.example/OnlyA",null));
        var worker=new ImportWorker(db,links);
        worker.process();
        worker.process();
        verify(links,times(1)).createLink(anyString(),eq(1L),anyString());
        assertThat(c.results(owner,id).getBody()).contains("1,done,https://short.example/OnlyA");
        assertThatThrownBy(()->c.results(other,id)).isInstanceOf(ResponseStatusException.class);
    }

    @Test void keyIsScopedAndRevocable() {
        var redis=mock(StringRedisTemplate.class,RETURNS_DEEP_STUBS);
        when(redis.opsForValue().increment(anyString())).thenReturn(2L);
        var links=mock(LinkService.class);
        var c=new IntegrationController(db,redis,links);
        var key=c.issue(owner,"links:read").getBody().get("key");
        var id=(Long)c.active(owner).get(0).get("id");
        assertThat(c.active(owner).toString()).doesNotContain(key);
        c.revoke(other,id);
        c.list(key,0);
        verify(links).findLinksForUser(1L,0,20,"","newest");
        assertThatThrownBy(()->c.create(key,"1234567890123456",null)).isInstanceOf(ResponseStatusException.class);
        c.revoke(owner,id);
        assertThatThrownBy(()->c.list(key,0)).isInstanceOf(ResponseStatusException.class);
    }

    @Test void healthPolicyRejectsUnapprovedHostsWithoutNetwork() {
        var c=new HealthController(db,true);
        assertThatThrownBy(()->c.schedule("OnlyA",other)).isInstanceOf(ResponseStatusException.class);
        c.schedule("OnlyA",owner);
        new HealthWorker(db,"").run();
        assertThat(c.list(owner).toString()).contains("outside policy");
        assertThat(c.list(other).toString()).doesNotContain("OnlyA");
    }
}
