package com.gogul.urlshortener.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gogul.urlshortener.client.SafeBrowsingLookupClient;
import com.gogul.urlshortener.model.UserRecord;
import com.gogul.urlshortener.service.JwtTokenService;
import jakarta.servlet.Filter;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockReset;

@EnabledIfEnvironmentVariable(named = "SHORTLY_WORKSPACE_HTTP_FIXTURE", matches = "yes")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "DB_URL=jdbc:postgresql://127.0.0.1:15438/shortly_test",
        "DB_USERNAME=postgres", "DB_PASSWORD=temporary_fixture_only",
        "REDIS_HOST=127.0.0.1", "REDIS_PORT=16389",
        "GOOGLE_CLIENT_ID=isolated-fixture", "GOOGLE_CLIENT_SECRET=isolated-fixture",
        "spring.kafka.listener.auto-startup=false", "spring.kafka.admin.auto-create=false"
})
class WorkspaceHttpTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired JwtTokenService tokens;
    @Autowired com.gogul.urlshortener.analytics.LinkEvents linkEvents;
    @Autowired com.gogul.urlshortener.service.RedisRefreshSessionService refreshSessions;
    @Autowired SessionRepository<? extends Session> sessions;
    @Autowired @Qualifier("springSessionRepositoryFilter") Filter sessionFilter;
    @Autowired ServletContext servletContext;
    @MockitoBean SafeBrowsingLookupClient safety;
    @MockitoBean(reset = MockReset.NONE) KafkaTemplate<String, Object> kafka;

    @DynamicPropertySource
    static void localKeys(DynamicPropertyRegistry properties) throws Exception {
        var keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        properties.add("JWT_PRIVATE_KEY", () -> Base64.getEncoder().encodeToString(keys.getPrivate().getEncoded()));
        properties.add("JWT_PUBLIC_KEY", () -> Base64.getEncoder().encodeToString(keys.getPublic().getEncoded()));
    }

    @Test
    void concurrentInvalidationReproducesSessionSaveFailure() throws Exception {
        String sessionId = createSession(sessions, "present");
        var request = new MockHttpServletRequest("GET", "/api/campaigns");
        request.setCookies(new Cookie("SESSION", encodeSession(sessionId)));
        var read = new CountDownLatch(1);
        var invalidated = new CountDownLatch(1);
        var pending = CompletableFuture.runAsync(() -> {
            try {
                sessionFilter.doFilter(request, new MockHttpServletResponse(), (wrapped, response) -> {
                    assertThat(((HttpServletRequest) wrapped).getSession(false).getAttribute("fixture"))
                            .isEqualTo("present");
                    read.countDown();
                    try {
                        if (!invalidated.await(5, TimeUnit.SECONDS)) throw new AssertionError("Deletion not observed");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(interrupted);
                    }
                });
            } catch (Exception failure) {
                throw new CompletionException(failure);
            }
        });
        try {
            assertThat(read.await(5, TimeUnit.SECONDS)).isTrue();
            sessions.deleteById(sessionId);
        } finally {
            invalidated.countDown();
        }
        assertThatThrownBy(() -> pending.get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("Session was invalidated");
    }

    @Test
    void jwtApiLeavesOauthSessionUntouchedAndFiftyRowsReachCsv() throws Exception {
        when(kafka.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));
        assertThat(servletContext.getFilterRegistrations().values()).anySatisfy(registration ->
                assertThat(registration.getUrlPatternMappings()).containsExactlyInAnyOrder("/oauth2/*", "/login/*"));
        long owner = db.queryForObject("INSERT INTO users(google_id,name,email) VALUES(?,?,?) RETURNING id",
                Long.class, UUID.randomUUID().toString(), "Bulk fixture", UUID.randomUUID()+"@example.invalid");
        String jwt = tokens.issue(new UserRecord(owner, null, null, null, null, null, null, null));
        String oauth = createSession(sessions, "oauth");
        var lastAccess = sessions.findById(oauth).getLastAccessedTime();
        String cookies = "shortly_access_token="+jwt+"; SESSION="+encodeSession(oauth);

        try (var http = HttpClient.newHttpClient()) {
            assertThat(send(http, "/api/links/imports", "", null, null).statusCode()).isEqualTo(401);
            var login = send(http, "/oauth2/authorization/google", "", null, null);
            assertThat(login.statusCode()).isEqualTo(302);
            assertThat(login.headers().firstValue("location").orElseThrow()).contains("state=");
            assertThat(login.headers().allValues("set-cookie")).anyMatch(cookie -> cookie.startsWith("SESSION="));
            assertThat(send(http, "/api/links/imports", cookies, null, null).statusCode()).isEqualTo(200);
            assertThat(sessions.findById(oauth).getLastAccessedTime()).isEqualTo(lastAccess);

            String csrf = json.readTree(send(http, "/api/auth/csrf", cookies, null, null).body()).get("token").asText();
            var job = UUID.randomUUID();
            String csv = "url\n" + IntStream.range(0, 50)
                    .mapToObj(n -> "https://example.invalid/" + job + "/" + n).collect(Collectors.joining("\n"));
            String body = "--bulk\r\nContent-Disposition: form-data; name=\"file\"; filename=\"links.csv\"\r\n"
                    + "Content-Type: text/csv\r\n\r\n" + csv + "\r\n--bulk--\r\n";
            assertThat(send(http, "/api/links/imports", cookies, job, body).statusCode()).isEqualTo(403);
            cookies += "; XSRF-TOKEN=" + csrf;
            for (int replay = 0; replay < 2; replay++) {
                var accepted = send(http, "/api/links/imports", cookies, job, body);
                assertThat(accepted.statusCode()).isEqualTo(202);
                assertThat(json.readTree(accepted.body()).get("id").asText()).isEqualTo(job.toString());
            }
            assertThat(db.queryForObject("SELECT count(*) FROM imports WHERE owner_id=?", Long.class, owner)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT count(*) FROM import_rows WHERE job=?", Long.class, job)).isEqualTo(50);

            int done = 0;
            boolean progressed = false;
            for (int attempt = 0; attempt < 16 && done < 50; attempt++) {
                var response = send(http, "/api/links/imports", cookies, null, null);
                assertThat(response.statusCode()).isEqualTo(200);
                var progress = json.readTree(response.body()).get(0);
                assertThat(progress.get("failed").asInt()).isZero();
                done = progress.get("done").asInt();
                progressed |= done > 0 && done < 50;
                if (done < 50) Thread.sleep(4000);
            }
            assertThat(progressed).isTrue();
            assertThat(done).isEqualTo(50);
            var results = send(http, "/api/links/imports/"+job+"/results", cookies, null, null);
            assertThat(results.statusCode()).isEqualTo(200);
            assertThat(results.body().lines().filter(line -> line.contains(",done,http")).count()).isEqualTo(50);
            assertThat(db.queryForObject("SELECT count(*) FROM urls WHERE user_id=?", Long.class, owner)).isEqualTo(50);
        }
    }

    private HttpResponse<String> send(HttpClient http, String path, String cookies, UUID job, String body)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path))
                .timeout(Duration.ofSeconds(8));
        if (!cookies.isBlank()) request.header("Cookie", cookies);
        if (job != null) {
            request.header("Idempotency-Key", job.toString())
                    .header("Content-Type", "multipart/form-data; boundary=bulk")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            int csrf = cookies.indexOf("; XSRF-TOKEN=");
            if (csrf >= 0) request.header("X-XSRF-TOKEN", cookies.substring(csrf + "; XSRF-TOKEN=".length()));
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String encodeSession(String id) {
        return Base64.getEncoder().encodeToString(id.getBytes(StandardCharsets.UTF_8));
    }

    private static <S extends Session> String createSession(SessionRepository<S> repository, String fixture) {
        S session = repository.createSession();
        session.setAttribute("fixture", fixture);
        repository.save(session);
        return session.getId();
    }
    private record CampaignUser(long id, String jwt, String csrf) {}

    private CampaignUser campaignUser(HttpClient http) throws Exception {
        long id = db.queryForObject("INSERT INTO users(google_id,name,email) VALUES(?,?,?) RETURNING id",
                Long.class, UUID.randomUUID().toString(), "Campaign fixture", UUID.randomUUID()+"@example.invalid");
        String jwt = tokens.issue(new UserRecord(id, null, null, null, null, null, null, null));
        var csrf = send(http, "/api/auth/csrf", "shortly_access_token="+jwt, null, null);
        return new CampaignUser(id, jwt, json.readTree(csrf.body()).get("token").asText());
    }

    private HttpRequest.Builder campaignRequest(CampaignUser user, String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/campaigns"+path))
                .header("Origin","http://localhost:5173")
                .header("Cookie","shortly_access_token="+user.jwt()+"; XSRF-TOKEN="+user.csrf())
                .header("X-XSRF-TOKEN",user.csrf());
    }

    private long createCampaign(HttpClient client, CampaignUser user, String name) throws Exception {
        var response=client.send(campaignRequest(user,"").header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(java.util.Map.of("name",name))))
                .build(),HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body()).get("id").asLong();
    }

    private void putLink(HttpClient client, HttpRequest.Builder builder, int expected) throws Exception {
        var result=client.send(builder.PUT(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).as("CORS rejection = %s", "Invalid CORS request".equals(result.body())).isEqualTo(expected);
    }

    private void campaignTotals(HttpClient client, CampaignUser user, long campaign, int links, int clicks, int visitors) throws Exception {
        var response=client.send(campaignRequest(user,"").GET().build(),HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        for(var row:json.readTree(response.body())) {
            if(row.get("id").asLong()!=campaign) continue;
            assertThat(row.get("links").asInt()).isEqualTo(links);
            assertThat(row.get("clicks").asInt()).isEqualTo(clicks);
            assertThat(row.get("visitors").asInt()).isEqualTo(visitors);
            return;
        }
        throw new AssertionError("Missing campaign");
    }

    @Test
    void campaignAssignment() throws Exception {
        try(var client=HttpClient.newHttpClient()) {
            var owner=campaignUser(client);
            var other=campaignUser(client);
            long first=createCampaign(client,owner,"Campaign A");
            long second=createCampaign(client,owner,"Campaign B");
            long foreign=createCampaign(client,other,"Campaign C");
            long base=java.util.concurrent.ThreadLocalRandom.current().nextLong(1,Long.MAX_VALUE-3);
            String code="USr2RFTna"+owner.id();
            for(int i=0;i<3;i++) db.update("INSERT INTO urls(id,user_id,short_code,original_url) VALUES(?,?,?,?)",
                    base+i,i==2?other.id():owner.id(),code+i,"https://example.invalid/"+i);
            for(int i=0;i<5;i++) {
                int index=i==4?1:0;
                var click=new com.gogul.urlshortener.analytics.ClickEvent(UUID.randomUUID(),1,base+index,
                        code+index,java.time.OffsetDateTime.now(),"GET","Fixture",null,java.util.Map.of(),
                        java.util.List.of("one","one","unknown","two","one").get(i),null,null,null,null);
                linkEvents.count(click);
                linkEvents.count(click); // redelivery must not inflate campaign totals
            }
            String a="/"+first+"/links/"+code;
            String b="/"+second+"/links/"+code;
            campaignTotals(client,owner,first,0,0,0);
            var preflight = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/campaigns"+a+0))
                    .header("Origin","http://localhost:5173")
                    .header("Access-Control-Request-Method","PUT")
                    .header("Access-Control-Request-Headers","x-xsrf-token")
                    .method("OPTIONS",HttpRequest.BodyPublishers.noBody()).build();
            assertThat(client.send(preflight,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
            putLink(client,campaignRequest(owner,a+0),200);
            putLink(client,campaignRequest(owner,a+0),200);
            campaignTotals(client,owner,first,1,4,2);
            putLink(client,campaignRequest(owner,a+1),200);
            campaignTotals(client,owner,first,2,5,2);
            putLink(client,campaignRequest(owner,b+0),200);
            campaignTotals(client,owner,first,1,1,1);
            campaignTotals(client,owner,second,1,4,2);
            putLink(client,campaignRequest(owner,a+9),404);
            putLink(client,campaignRequest(owner,a+2),404);
            putLink(client,campaignRequest(owner,"/"+foreign+"/links/"+code+0),404);
            putLink(client,campaignRequest(owner,a+0).setHeader("Cookie","XSRF-TOKEN="+owner.csrf()),401);
            putLink(client,campaignRequest(owner,a+0).setHeader("X-XSRF-TOKEN","invalid"),403);
            putLink(client,campaignRequest(owner,a+0).setHeader("Origin","https://untrusted.invalid"),403);
            try(var fresh=HttpClient.newHttpClient()){
                campaignTotals(fresh,owner,second,1,4,2);
                var members=fresh.send(campaignRequest(owner,"/"+second+"/links").GET().build(),HttpResponse.BodyHandlers.ofString());
                assertThat(json.readTree(members.body()).get(0).get("short_code").asText()).isEqualTo(code+0);
            }
            var moves=IntStream.range(0,8).mapToObj(i->client.sendAsync(campaignRequest(owner,(i%2==0?a:b)+0)
                    .PUT(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.discarding())).toList();
            for(var move:moves) assertThat(move.get(15,TimeUnit.SECONDS).statusCode()).isEqualTo(200);
            assertThat(db.queryForList("SELECT campaign_id FROM campaign_links WHERE link_id=?",Long.class,base))
                    .hasSize(1).allMatch(id->id==first || id==second);
            if ("yes".equals(System.getenv("SHORTLY_CAMPAIGN_BROWSER"))) {
                var browser = new ProcessBuilder("node", "../../tests/e2e/campaign-assignment.cjs")
                        .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                        .redirectError(ProcessBuilder.Redirect.INHERIT).start();
                try (var input = browser.getOutputStream()) {
                    input.write((port+"\n"+owner.jwt()+"\n"+refreshSessions.create(owner.id()).rawToken()+"\n"+code+0)
                            .getBytes(StandardCharsets.UTF_8));
                }
                try {
                    assertThat(browser.waitFor(60, TimeUnit.SECONDS)).isTrue();
                    assertThat(browser.exitValue()).isZero();
                } finally { browser.destroy(); }
            }
        }
    }
}
