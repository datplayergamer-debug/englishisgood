package stu.edu.vn.englishbackend;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import stu.edu.vn.englishbackend.auth.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@Import(AuthIntegrationTest.AdminProbe.class)
@EnabledIfEnvironmentVariable(named="DB_INTEGRATION_ENABLED",matches="true")
class AuthIntegrationTest {
    @Autowired AuthService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Value("${local.server.port}") int port;
    private final ObjectMapper json=JsonMapper.builder().build();
    private final HttpClient http=HttpClient.newHttpClient();
    private static final String PASSWORD="test-auth-password-123";
    private String email;
    @BeforeEach void setup() {
        email="auth-"+UUID.randomUUID()+"@example.test";
        service.register(new AuthDtos.Register("Người học",email,PASSWORD));
    }
    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id IN (SELECT id FROM users WHERE email=?)",email);
        jdbc.update("DELETE FROM users WHERE email=?",email);
    }
    @Test void registerReturnsNoSessionAndCannotChooseAdmin() throws Exception {
        jdbc.update("DELETE FROM users WHERE email=?",email);
        Reply response=call("POST","/auth/register",Map.of("email",email,"password",PASSWORD,"displayName","Bạn mới","role","ADMIN"),null);
        assertThat(response.status).isEqualTo(201);
        assertThat(response.body.has("accessToken")).isFalse();
        assertThat(response.body.has("refreshToken")).isFalse();
        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE email=?",String.class,email)).isEqualTo("USER");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE user_id IN (SELECT id FROM users WHERE email=?)",Integer.class,email)).isZero();
        assertThat(call("GET","/me",null,null).status).isEqualTo(401);
        assertThat(call("POST","/auth/register",Map.of("email",email,"password",PASSWORD,"displayName","Trùng"),null).status).isEqualTo(409);
    }
    @Test void loginAndMeExposeOnlyPublicProfile() throws Exception {
        Reply login=login();assertThat(login.status).isEqualTo(200);
        assertThat(login.body.path("tokenType").asString()).isEqualTo("Bearer");
        assertThat(login.body.toString()).doesNotContain("passwordHash","password_hash",PASSWORD);
        assertThat(login.body.path("user").path("avatarUrl").isNull()).isTrue();
        Reply me=call("GET","/me",null,access(login));
        assertThat(me.status).isEqualTo(200);assertThat(me.body.path("email").asString()).isEqualTo(email);
        assertThat(call("PATCH","/me",Map.of("displayName","Tên mới","role","ADMIN"),access(login)).body.path("role").asString()).isEqualTo("USER");
        assertThat(call("GET","/admin/probe",null,access(login)).status).isEqualTo(403);
        jdbc.update("UPDATE users SET role='ADMIN' WHERE email=?",email);
        assertThat(call("GET","/admin/probe",null,access(login)).status).isEqualTo(200);
        assertThat(call("GET","/admin/not-created",null,access(login)).status).isEqualTo(404);
    }
    @Test void avatarUpdateIsAtomicAndOnlyAccessibleToItsOwner() throws Exception {
        String token = access(login());
        assertThat(call("GET", "/me/avatar", null, null).status).isEqualTo(401);
        assertThat(call("GET", "/me/avatar", null, token).status).isEqualTo(404);

        Reply updated = call("PATCH", "/me", Map.of("displayName", "Ảnh mới",
                "avatarJpeg", image(Color.BLUE, 256, "JPEG")), token);
        assertThat(updated.status).isEqualTo(200);
        assertThat(updated.body.path("avatarUrl").asString()).isEqualTo("/api/v1/me/avatar");
        assertThat(updated.body.has("avatarJpeg")).isFalse();
        String afterUpload = avatar(token);
        assertThat(ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(afterUpload))).getWidth())
                .isEqualTo(256);

        for (String invalid : List.of("invalid", image(Color.BLUE, 257, "JPEG"), image(Color.BLUE, 256, "PNG"))) {
            Reply rejected = call("PATCH", "/me", Map.of("displayName", "Không được lưu", "avatarJpeg", invalid), token);
            assertThat(rejected.status).isEqualTo(422);
            assertThat(rejected.body.path("code").asString()).isEqualTo("AVATAR_INVALID");
        }
        assertThat(call("GET", "/me", null, token).body.path("displayName").asString()).isEqualTo("Ảnh mới");
        assertThat(avatar(token)).isEqualTo(afterUpload);
        assertThat(call("PATCH", "/me", Map.of("displayName", "Đổi tên"), token).status).isEqualTo(200);
        assertThat(avatar(access(login()))).isEqualTo(afterUpload);

        String other = "avatar-" + UUID.randomUUID() + "@example.test";
        service.register(new AuthDtos.Register("Tài khoản khác", other, PASSWORD));
        try {
            String otherToken = access(call("POST", "/auth/login", Map.of("email", other, "password", PASSWORD), null));
            assertThat(call("GET", "/me/avatar", null, otherToken).status).isEqualTo(404);
            assertThat(call("PATCH", "/me", Map.of("displayName", "Tài khoản khác",
                    "avatarJpeg", image(Color.RED, 128, "JPEG")), otherToken).status).isEqualTo(200);
            assertThat(avatar(otherToken)).isNotEqualTo(afterUpload);
            assertThat(avatar(token)).isEqualTo(afterUpload);
        } finally {
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id IN (SELECT id FROM users WHERE email=?)", other);
            jdbc.update("DELETE FROM users WHERE email=?", other);
        }

        assertThat(call("PATCH", "/me", Map.of("displayName", "Đổi tên",
                "avatarJpeg", image(Color.GREEN, 128, "JPEG")), token).status).isEqualTo(200);
        assertThat(avatar(token)).isNotEqualTo(afterUpload);
    }

    private String avatar(String token) throws Exception {
        Reply reply = call("GET", "/me/avatar", null, token);
        assertThat(reply.status).isEqualTo(200);
        return reply.body.path("jpeg").asString();
    }

    private static String image(Color color, int size, String format) throws Exception {
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, size, size);
        graphics.dispose();
        var bytes = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, bytes)).isTrue();
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    @Test void wrongLoginHasSameMessageAndValidationRejectsUtf8Overflow() throws Exception {
        Reply wrong=call("POST","/auth/login",Map.of("email",email,"password","incorrect-password"),null);
        Reply unknown=call("POST","/auth/login",Map.of("email","missing@example.test","password","incorrect-password"),null);
        assertThat(wrong.status).isEqualTo(401);assertThat(unknown.body).isEqualTo(wrong.body);
        assertThat(call("POST","/auth/register",Map.of("email",email,"password","ấ".repeat(25),"displayName","Tên"),null).status).isEqualTo(422);
        assertThat(call("POST","/auth/refresh",Map.of("refreshToken","invalid"),null).status).isEqualTo(422);
    }
    @Test void refreshRotatesKeepsDeadlineAndStoresOnlyHash() throws Exception {
        Reply first=login();String old=refresh(first);
        Reply next=call("POST","/auth/refresh",Map.of("refreshToken",old),null);
        assertThat(next.status).isEqualTo(200);assertThat(refresh(next)).isNotEqualTo(old);
        // MySQL DATETIME(3) truncates sub-millisecond precision.
        assertThat(Instant.parse(next.body.path("refreshExpiresAt").asString()).toEpochMilli())
                .isEqualTo(Instant.parse(first.body.path("refreshExpiresAt").asString()).toEpochMilli());
        assertThat(jdbc.queryForList("SELECT token_hash FROM refresh_tokens WHERE user_id IN (SELECT id FROM users WHERE email=?)",String.class,email))
                .contains(AuthService.hash(old),AuthService.hash(refresh(next))).doesNotContain(old,refresh(next));
        assertThat(call("GET","/me",null,access(next)).status).isEqualTo(200);
    }
    @Test void replayRevocationCommitsAndRejectsAllPreviouslyIssuedTokens() throws Exception {
        Reply first=login();Reply second=call("POST","/auth/refresh",Map.of("refreshToken",refresh(first)),null);
        assertThat(second.status).isEqualTo(200);
        assertThat(call("POST","/auth/refresh",Map.of("refreshToken",refresh(first)),null).status).isEqualTo(401);
        assertThat(jdbc.queryForObject("SELECT token_version FROM users WHERE email=?",Long.class,email)).isEqualTo(1L);
        assertThat(call("GET","/me",null,access(second)).status).isEqualTo(401);
        assertThat(call("POST","/auth/refresh",Map.of("refreshToken",refresh(second)),null).status).isEqualTo(401);
    }
    @Test void concurrentRotationAllowsOnlyOneSuccess() {
        Reply first=uncheckedLogin();
        var a=CompletableFuture.supplyAsync(() -> uncheckedRefresh(refresh(first)));
        var b=CompletableFuture.supplyAsync(() -> uncheckedRefresh(refresh(first)));
        assertThat(List.of(a.join().status,b.join().status)).containsExactlyInAnyOrder(200,401);
    }
    @Test void logoutRevokesAccessAndRefreshOnOtherDevices() throws Exception {
        Reply a=login(),b=login();
        assertThat(call("POST","/auth/logout",null,access(a)).status).isEqualTo(204);
        assertThat(call("GET","/me",null,access(b)).status).isEqualTo(401);
        assertThat(uncheckedRefresh(refresh(b)).status).isEqualTo(401);
    }
    @Test void passwordChangeChecksOldPasswordAndRevokesAllSessions() throws Exception {
        Reply a=login();
        assertThat(call("PATCH","/me/password",Map.of("currentPassword","not-correct-123","newPassword","new-password-123"),access(a)).status).isEqualTo(422);
        assertThat(call("GET","/me",null,access(a)).status).isEqualTo(200);
        assertThat(call("PATCH","/me/password",Map.of("currentPassword",PASSWORD,"newPassword","new-password-123"),access(a)).status).isEqualTo(204);
        assertThat(call("GET","/me",null,access(a)).status).isEqualTo(401);
        assertThat(uncheckedRefresh(refresh(a)).status).isEqualTo(401);
        assertThat(call("POST","/auth/login",Map.of("email",email,"password","new-password-123"),null).status).isEqualTo(200);
    }
    @Test void expiredAndInvalidJwtsFailButRefreshRemainsUsable() throws Exception {
        Reply a=login();String id=a.body.path("user").path("id").asString();
        for (String token : List.of("invalid.jwt.signature",signed(id,"wrong-issuer","english-clients",Instant.now().plusSeconds(30),0),
                signed(id,"english-backend","wrong-audience",Instant.now().plusSeconds(30),0),
                signed(id,"english-backend","english-clients",Instant.now().minusSeconds(120),0),
                signed(id,"english-backend","english-clients",Instant.now().plusSeconds(30),99))) {
            assertThat(call("GET","/me",null,token).status).isEqualTo(401);
        }
        assertThat(uncheckedRefresh(refresh(a)).status).isEqualTo(200);
    }
    @Test void expiredRefreshCannotCreateNewSession() throws Exception {
        Reply a=login();jdbc.update("UPDATE refresh_tokens SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE token_hash=?",AuthService.hash(refresh(a)));
        assertThat(uncheckedRefresh(refresh(a)).status).isEqualTo(401);
    }
    @Test @SuppressWarnings("resource") void databaseUnavailableIs503ForLoginAndBearerWithoutDiscardingSession() throws Exception {
        Reply session=login();var pool=(com.zaxxer.hikari.HikariDataSource)jdbc.getDataSource();String original=pool.getPassword();
        try {
            pool.getHikariConfigMXBean().setPassword("invalid-pool-test-password");pool.getHikariPoolMXBean().softEvictConnections();
            for(Reply reply:List.of(call("GET","/me",null,access(session)),call("POST","/auth/login",Map.of("email",email,"password",PASSWORD),null))) {
                assertThat(reply.status).isEqualTo(503);assertThat(reply.body.path("code").asString()).isEqualTo("SERVICE_UNAVAILABLE");
                assertThat(reply.body.toString()).doesNotContain(original,"jdbc:","english_test");
            }
        } finally {
            pool.getHikariConfigMXBean().setPassword(original);pool.getHikariPoolMXBean().softEvictConnections();
            for(int attempt=0;attempt<5;attempt++) {
                try(var connection=pool.getConnection()) { break; }
                catch(java.sql.SQLException ex) { if(attempt==4)throw ex;Thread.sleep(100); }
            }
        }
        assertThat(call("GET","/me",null,access(session)).status).isEqualTo(200);
    }
    private String signed(String id,String issuer,String audience,Instant expiry,long version) {
        var claims=JwtClaimsSet.builder().subject(id).issuer(issuer).audience(List.of(audience))
                .issuedAt(Instant.now().minusSeconds(300)).expiresAt(expiry).claim("ver",version).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
    }
    private Reply login() throws Exception { return call("POST","/auth/login",Map.of("email",email,"password",PASSWORD),null); }
    private Reply uncheckedLogin() { try { return login(); } catch (Exception ex) { throw new RuntimeException(ex); } }
    private Reply uncheckedRefresh(String token) { try { return call("POST","/auth/refresh",Map.of("refreshToken",token),null); } catch (Exception ex) { throw new RuntimeException(ex); } }
    private String access(Reply r) { return r.body.path("accessToken").asString(); }
    private String refresh(Reply r) { return r.body.path("refreshToken").asString(); }
    private Reply call(String method,String path,Object body,String token) throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15)).header("Content-Type","application/json");
        if (token!=null) req.header("Authorization","Bearer "+token);
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(),response.body().isEmpty()?json.createObjectNode():json.readTree(response.body()));
    }
    private record Reply(int status,JsonNode body) {}
    @RestController static class AdminProbe { @GetMapping("/api/v1/admin/probe") public Map<String,Boolean> probe() { return Map.of("allowed",true); } }
}
