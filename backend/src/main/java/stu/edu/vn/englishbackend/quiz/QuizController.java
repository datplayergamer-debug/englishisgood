package stu.edu.vn.englishbackend.quiz;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
public class QuizController {
    private static final String PUBLIC_QUIZZES = """
            SELECT q.id, q.topic_id, q.title,
                (SELECT COUNT(*) FROM quiz_questions WHERE quiz_id = q.id) AS question_count
            FROM quizzes q JOIN topics t ON t.id = q.topic_id
            WHERE q.status = 'PUBLISHED' AND t.status = 'PUBLISHED'
            """;
    private static final RowMapper<QuizSummary> SUMMARY = (row, index) -> new QuizSummary(
            row.getLong("id"), row.getLong("topic_id"), row.getString("title"), row.getInt("question_count"));

    private final JdbcTemplate jdbc;

    private final QuizAttemptService attempts;

    public QuizController(JdbcTemplate jdbc, QuizAttemptService attempts) {
        this.jdbc = jdbc;
        this.attempts = attempts;
    }

    @PostMapping("/quiz-attempts")
    public QuizAttemptService.QuizResult submit(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return attempts.submit(Long.parseLong(jwt.getSubject()), body);
    }

    @GetMapping("/topics/{topicId}/quizzes")
    @Transactional(readOnly = true)
    public List<QuizSummary> quizzes(@PathVariable @Positive long topicId) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM topics WHERE id = ? AND status = 'PUBLISHED')",
                Boolean.class, topicId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return jdbc.query(PUBLIC_QUIZZES + "AND q.topic_id = ? ORDER BY q.id", SUMMARY, topicId);
    }

    @GetMapping("/quizzes/{quizId}")
    @Transactional(readOnly = true)
    public QuizDetail quiz(@PathVariable @Positive long quizId) {
        QuizSummary summary;
        try {
            summary = jdbc.queryForObject(PUBLIC_QUIZZES + "AND q.id = ?", SUMMARY, quizId);
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var questions = jdbc.query("""
                SELECT id, prompt, option_a, option_b, option_c, option_d
                FROM quiz_questions WHERE quiz_id = ? ORDER BY position
                """, (row, index) -> new QuizQuestion(row.getLong("id"), row.getString("prompt"), options(row)), quizId);
        return new QuizDetail(summary.id(), summary.topicId(), summary.title(), summary.questionCount(), questions);
    }

    static List<QuizOption> options(ResultSet row) throws SQLException {
        return List.of(new QuizOption("A", row.getString("option_a")), new QuizOption("B", row.getString("option_b")),
                new QuizOption("C", row.getString("option_c")), new QuizOption("D", row.getString("option_d")));
    }

    public record QuizSummary(long id, long topicId, String title, int questionCount) {}
    public record QuizDetail(long id, long topicId, String title, int questionCount, List<QuizQuestion> questions) {}
    public record QuizQuestion(long id, String prompt, List<QuizOption> options) {}
    public record QuizOption(String key, String text) {}
}
