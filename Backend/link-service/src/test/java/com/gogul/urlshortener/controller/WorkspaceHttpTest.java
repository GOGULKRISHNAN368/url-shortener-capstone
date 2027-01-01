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
}
