package stu.edu.vn.englishbackend;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.validation.Validator;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import stu.edu.vn.englishbackend.bootstrap.AdminBootstrapService;
import stu.edu.vn.englishbackend.user.User;
import stu.edu.vn.englishbackend.user.UserRepository;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "DB_INTEGRATION_ENABLED", matches = "true")
class FoundationIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;
    @Autowired UserRepository users;
    @Autowired Validator validator;
    @Value("${local.server.port}") int port;
    private static final String PASSWORD = "integration-password-123";
    private static final String HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void migrationSeedAndRepeatedMigrateAreStable() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM topics WHERE status='PUBLISHED'", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM vocabulary WHERE status='PUBLISHED'", Integer.class)).isEqualTo(18);
        assertThat(jdbc.queryForObject("SELECT meaning_vi FROM vocabulary WHERE id=203", String.class)).isEqualTo("cơ sở dữ liệu");
        assertThat(jdbc.queryForObject("SELECT example_vi FROM vocabulary WHERE id=306", String.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM vocabulary WHERE status IN ('DRAFT','HIDDEN')", Integer.class)).isEqualTo(2);
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM vocabulary", Integer.class)).isEqualTo(20);
    }

    @Test
    void storySeedMatchesEveryBlank() {
        var stories = jdbc.queryForList("""
                SELECT id, title, body_template, sentence_count FROM stories
                WHERE status='PUBLISHED' ORDER BY title
                """);
        assertThat(stories).extracting(row -> row.get("title"))
                .containsExactly("A Weekend in George Town", "Ten Minutes a Day");
        for (var story : stories) {
            var keywords = jdbc.queryForList("""
                    SELECT blank_number, answer_form FROM story_keywords
                    WHERE story_id=? ORDER BY blank_number
                    """, story.get("id"));
            assertThat(keywords).hasSizeGreaterThanOrEqualTo(5);
            String body = (String) story.get("body_template");
            var markers = java.util.regex.Pattern.compile("\\{\\{([1-9][0-9]*)}}").matcher(body);
            assertThat(markers.results().map(marker -> Integer.parseInt(marker.group(1))).toList())
                    .containsExactlyElementsOf(keywords.stream().map(row -> (Integer) row.get("blank_number")).toList());
            for (var keyword : keywords) {
                body = body.replace("{{" + keyword.get("blank_number") + "}}", (String) keyword.get("answer_form"));
            }
            assertThat(body).doesNotContain("{{", "}}");
            assertThat(body.lines().toList()).hasSize((Integer) story.get("sentence_count"));
            assertThat(body.lines().toList()).hasSizeBetween(10, 15).allMatch(sentence -> sentence.endsWith("."));
            if ("Ten Minutes a Day".equals(story.get("title"))) {
                assertThat(body).contains("she practiced saying");
            } else {
                assertThat(body).contains("two bus tickets", "they explored the streets");
            }
        }
    }

    @Test
    @Transactional
    void storyHistoryKeepsTheOriginalTextAndAnswer() {
        insertUser("story@example.test", "USER");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email='story@example.test'", Long.class);
        Long original = jdbc.queryForObject("SELECT id FROM stories WHERE title='Ten Minutes a Day'", Long.class);
        String originalBody = jdbc.queryForObject("SELECT body_template FROM stories WHERE id=?", String.class, original);
        String attemptId = "ab42ae55-654f-4618-bbc9-3a4bd6204401";
        String attempt = """
                INSERT INTO story_attempts (attempt_id,user_id,story_id,mode,request_hash,correct_count,total_count,score)
                VALUES (?,?,?,?,?,1,5,?)
                """;
        String hash = "a".repeat(64);
        assertThatThrownBy(() -> jdbc.update(attempt, attemptId, userId, original, "easy", hash, 2))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(attempt, attemptId, userId, original, "HARD", hash, 11))
                .isInstanceOf(DataAccessException.class);
        jdbc.update(attempt, attemptId, userId, original, "HARD", hash, 2);
        assertThatThrownBy(() -> jdbc.update(attempt, attemptId, userId, original, "HARD", hash, 2))
                .isInstanceOf(DataAccessException.class);
        jdbc.update("""
                INSERT INTO stories (topic_id,replaces_story_id,title,body_template,sentence_count)
                VALUES (1,?,'Mai at the Club',?,10)
                """, original, originalBody.replace("she {{3}} saying", "she will {{3}} saying"));
        Long replacement = jdbc.queryForObject("SELECT id FROM stories WHERE replaces_story_id=?", Long.class, original);
        String keyword = """
                INSERT INTO story_keywords (story_id,topic_id,vocabulary_id,blank_number,answer_form)
                VALUES (?,1,?,?,?)
                """;
        assertThatThrownBy(() -> jdbc.update(keyword, replacement, 301, 3, "journey"))
                .isInstanceOf(DataAccessException.class);
        jdbc.update("""
                INSERT INTO story_keywords (story_id,topic_id,vocabulary_id,blank_number,answer_form)
                SELECT ?,topic_id,vocabulary_id,blank_number,IF(blank_number=3,'practice',answer_form)
                FROM story_keywords WHERE story_id=?
                """, replacement, original);
        assertThatThrownBy(() -> jdbc.update(keyword, replacement, 104, 3, "practice"))
                .isInstanceOf(DataAccessException.class);

        String answer = """
                INSERT INTO story_answers (attempt_id,keyword_id,story_id,submitted_text,is_correct)
                SELECT ?,id,?, ?, TRUE FROM story_keywords WHERE story_id=? AND blank_number=3
                """;
        assertThatThrownBy(() -> jdbc.update(answer, attemptId, original, "practice", replacement))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(answer, attemptId, replacement, "practice", replacement))
                .isInstanceOf(DataAccessException.class);
        jdbc.update(answer, attemptId, original, "practiced", original);

        jdbc.update("UPDATE stories SET status='HIDDEN' WHERE id=?", original);
        jdbc.update("UPDATE stories SET status='PUBLISHED' WHERE id=?", replacement);
        assertThat(jdbc.queryForMap("""
                SELECT s.body_template, k.answer_form, a.submitted_text
                FROM story_answers a
                JOIN stories s ON s.id=a.story_id
                JOIN story_keywords k ON k.id=a.keyword_id
                WHERE a.attempt_id=?
                """, attemptId)).containsEntry("body_template", originalBody)
                .containsEntry("answer_form", "practiced").containsEntry("submitted_text", "practiced");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM stories WHERE id=?", original))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional
    void quizAnswersKeepTheirPublishedVersion() {
        insertUser("quiz@example.test", "USER");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email='quiz@example.test'", Long.class);
        jdbc.update("INSERT INTO quizzes (topic_id,title,status,published_at) VALUES (1,'Quiz gốc','PUBLISHED',UTC_TIMESTAMP(3))");
        Long original = jdbc.queryForObject("SELECT id FROM quizzes WHERE title='Quiz gốc'", Long.class);
        jdbc.update("INSERT INTO quizzes (topic_id,replaces_quiz_id,title) VALUES (1,?,'Quiz mới')", original);
        Long replacement = jdbc.queryForObject("SELECT id FROM quizzes WHERE replaces_quiz_id=?", Long.class, original);
        String question = """
                INSERT INTO quiz_questions (quiz_id,position,prompt,option_a,option_b,option_c,option_d,correct_key)
                VALUES (?,1,'Chọn nghĩa đúng','mới','cũ','nhanh','chậm',?)
                """;
        jdbc.update(question, original, "A");
        jdbc.update(question, replacement, "B");
        Long oldQuestion = jdbc.queryForObject("SELECT id FROM quiz_questions WHERE quiz_id=?", Long.class, original);
        Long newQuestion = jdbc.queryForObject("SELECT id FROM quiz_questions WHERE quiz_id=?", Long.class, replacement);

        String attemptId = "7b398a3e-8bc2-4ed3-9f3e-82d438959a27";
        String attempt = """
                INSERT INTO quiz_attempts (attempt_id,user_id,quiz_id,request_hash,correct_count,total_count,score)
                VALUES (?,?,?,?,0,?,0.00)
                """;
        assertThatThrownBy(() -> jdbc.update(attempt, attemptId, userId, original, "a".repeat(64), 0))
                .isInstanceOf(DataAccessException.class);
        jdbc.update(attempt, attemptId, userId, original, "a".repeat(64), 1);
        assertThatThrownBy(() -> jdbc.update(attempt, attemptId, userId, original, "a".repeat(64), 1))
                .isInstanceOf(DataAccessException.class);

        String answer = """
                INSERT INTO quiz_answers (attempt_id,question_id,quiz_id,selected_key,is_correct) VALUES (?,?,?,?,?)
                """;
        assertThatThrownBy(() -> jdbc.update(answer, attemptId, newQuestion, original, "B", true))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(answer, attemptId, newQuestion, replacement, "B", true))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(answer, attemptId, oldQuestion, original, "a", false))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(answer, attemptId, oldQuestion, original, null, true))
                .isInstanceOf(DataAccessException.class);
        jdbc.update(answer, attemptId, oldQuestion, original, null, false);

        jdbc.update("UPDATE quizzes SET status='HIDDEN' WHERE id=?", original);
        jdbc.update("UPDATE quizzes SET status='PUBLISHED', published_at=UTC_TIMESTAMP(3) WHERE id=?", replacement);
        assertThat(jdbc.queryForMap("""
                SELECT q.correct_key, a.selected_key
                FROM quiz_answers a JOIN quiz_questions q ON q.id=a.question_id
                WHERE a.attempt_id=?
                """, attemptId)).containsEntry("correct_key", "A").containsEntry("selected_key", null);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM quiz_questions WHERE id=?", oldQuestion))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional
    void bootstrapPersistsHashAndNeverChangesExistingAccount() {
        var service = new AdminBootstrapService(users, validator);
        assertThat(service.create(" Admin@Test.Example ", PASSWORD)).isTrue();
        User admin = users.findByEmail("admin@test.example").orElseThrow();
        String oldHash = admin.getPasswordHash();
        assertThat(new BCryptPasswordEncoder().matches(PASSWORD, oldHash)).isTrue();
        assertThat(service.create("admin@test.example", "a-different-password")).isFalse();
        assertThat(users.findByEmail("admin@test.example").orElseThrow().getPasswordHash()).isEqualTo(oldHash);
        users.saveAndFlush(new User("user@test.example", HASH, "Người học", "USER"));
        assertThatThrownBy(() -> service.create("user@test.example", PASSWORD)).isInstanceOf(IllegalStateException.class);
        assertThat(users.findByEmail("user@test.example").orElseThrow().getRole()).isEqualTo("USER");
    }

    @Test
    @Transactional
    void databaseRejectsDuplicateEmailsAndInvalidRoles() {
        insertUser("learner@example.test", "USER");
        assertThatThrownBy(() -> insertUser("learner@example.test", "USER")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertUser("Upper@example.test", "USER")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertUser("other@example.test", "OWNER")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertUser("other@example.test", "admin")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE users SET password_hash='plaintext' WHERE email='learner@example.test'"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional
    void notebookUniqueAndForeignKeysPreventDuplicateAndDataLoss() {
        insertUser("notebook@example.test", "USER");
        Long id = jdbc.queryForObject("SELECT id FROM users WHERE email='notebook@example.test'", Long.class);
        jdbc.update("INSERT INTO notebook_entries(user_id,vocabulary_id) VALUES (?,101)", id);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO notebook_entries(user_id,vocabulary_id) VALUES (?,101)", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO notebook_entries(user_id,vocabulary_id) VALUES (?,999999)", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO notebook_entries(user_id,vocabulary_id) VALUES (999999,101)"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM vocabulary WHERE id=101")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM users WHERE id=?", id)).isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional
    void contentConstraintsAndGeneratedIdsWork() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO topics(name,status) VALUES ('bad','INVALID')"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO topics(name,status) VALUES ('   ','DRAFT')"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE vocabulary SET meaning_vi=' ' WHERE id=101"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE vocabulary SET status='published' WHERE id=101"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE vocabulary SET topic_id=999999 WHERE id=101"))
                .isInstanceOf(DataAccessException.class);
        jdbc.update("INSERT INTO topics(name) VALUES ('Chủ đề mới')");
        assertThat(jdbc.queryForObject("SELECT id FROM topics WHERE name='Chủ đề mới'", Long.class)).isGreaterThan(91);
        jdbc.update("INSERT INTO vocabulary(topic_id,word,phonetic,meaning_vi,example_en) VALUES (1,'new','/njuː/','mới','A new word.')");
        assertThat(jdbc.queryForObject("SELECT id FROM vocabulary WHERE word='new'", Long.class)).isGreaterThan(902);
    }

    @Test
    void healthAndClosedRoutesUseSafeResponses() throws Exception {
        var health = get("/api/v1/health");
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(health.body()).isEqualTo("{\"status\":\"UP\"}");
        for (String path : new String[]{"/api/v1/me", "/api/v1/admin/users", "/v3/api-docs", "/actuator/env"}) {
            var response = get(path);
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).contains("AUTH_REQUIRED").doesNotContain("password", "jdbc:");
        }
    }

    @Test
    void databaseConnectionFailureReturns503WithoutLeakingCredentials() throws Exception {
        var pool = (HikariDataSource) jdbc.getDataSource();
        String original = pool.getPassword();
        try {
            pool.getHikariConfigMXBean().setPassword("intentionally-invalid-test-password");
            pool.getHikariPoolMXBean().softEvictConnections();
            var response = get("/api/v1/health");
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(response.body()).contains("SERVICE_UNAVAILABLE")
                    .doesNotContain(original, "jdbc:", "english_test", "SQLException", "stackTrace");
        } finally {
            pool.getHikariConfigMXBean().setPassword(original);
            pool.getHikariPoolMXBean().softEvictConnections();
        }
        assertThat(get("/api/v1/health").statusCode()).isEqualTo(200);
    }

    private void insertUser(String email, String role) {
        jdbc.update("INSERT INTO users(email,password_hash,display_name,role) VALUES (?,?,'Người học',?)", email, HASH, role);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
}
