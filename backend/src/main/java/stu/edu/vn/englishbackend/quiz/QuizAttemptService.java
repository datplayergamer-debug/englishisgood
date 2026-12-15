package stu.edu.vn.englishbackend.quiz;

import com.fasterxml.jackson.annotation.JsonInclude;
import stu.edu.vn.englishbackend.daily.DailyPlanService;
import stu.edu.vn.englishbackend.daily.DailyPlanService.TaskType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import stu.edu.vn.englishbackend.quiz.QuizController.QuizOption;
import tools.jackson.databind.JsonNode;

@Service
public class QuizAttemptService {
    private static final String ATTEMPTS = """
            SELECT a.attempt_id, a.user_id, a.quiz_id, a.request_hash, a.score,
                   a.correct_count, a.total_count, a.submitted_at, q.title
            FROM quiz_attempts a JOIN quizzes q ON q.id = a.quiz_id
            """;
    private static final RowMapper<Stored> STORED = (row, index) -> new Stored(
            row.getLong("user_id"), row.getString("request_hash"),
            new QuizHistoryItem("QUIZ", row.getString("attempt_id"), row.getLong("quiz_id"),
                    row.getString("title"), row.getBigDecimal("score"), row.getInt("correct_count"),
                    row.getInt("total_count"), row.getObject("submitted_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)));

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final DailyPlanService plans;

    public QuizAttemptService(JdbcTemplate jdbc, PlatformTransactionManager manager, DailyPlanService plans) {
        this.jdbc = jdbc;
        this.plans = plans;
        this.transaction = new TransactionTemplate(manager);
    }

    public QuizResult submit(long owner, JsonNode body) {
        Submission input = Submission.parse(body);
        try {
            return transaction.execute(status -> {
                plans.lockOwner(owner);
                Stored existing = find(input.id);
                return existing == null ? gradeAndSave(owner, input) : replay(owner, input, existing);
            });
        } catch (DuplicateKeyException race) {
            return transaction.execute(status -> {
                plans.lockOwner(owner);
                Stored existing = find(input.id);
                if (existing == null) throw race;
                return replay(owner, input, existing);
            });
        }
    }

    public List<QuizHistoryItem> history(long owner) {
        return jdbc.query(ATTEMPTS + "WHERE a.user_id = ? ORDER BY a.submitted_at DESC, a.attempt_id DESC",
                STORED, owner).stream().map(stored -> stored.summary()).toList();
    }

    public QuizResult detail(long owner, String id) {
        String attemptId = parseId(id);
        return jdbc.query(ATTEMPTS + "WHERE a.attempt_id = ? AND a.user_id = ?", STORED, attemptId, owner)
                .stream().findFirst().map(attempt -> result(attemptId, attempt))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Stored find(String id) {
        return jdbc.query(ATTEMPTS + "WHERE a.attempt_id = ?", STORED, id).stream().findFirst().orElse(null);
    }

    private QuizResult replay(long owner, Submission input, Stored existing) {
        if (existing.owner != owner) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!existing.hash.equals(input.hash)) throw new Conflict();
        return result(input.id, existing);
    }

    private QuizResult gradeAndSave(long owner, Submission input) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject(
                """
                SELECT EXISTS(
                    SELECT 1 FROM quizzes q JOIN topics t ON t.id = q.topic_id
                    WHERE q.id = ? AND q.published_at IS NOT NULL
                      AND t.deleted_at IS NULL
                )
                """,
                Boolean.class, input.quizId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var keys = jdbc.query("SELECT id, correct_key FROM quiz_questions WHERE quiz_id = ?",
                (row, index) -> new AnswerKey(row.getLong("id"), row.getString("correct_key")), input.quizId);
        if (keys.isEmpty() || keys.size() != input.answers.size()
                || keys.stream().anyMatch(key -> !input.answers.containsKey(key.id))) throw invalid();
        int correct = (int) keys.stream().filter(key -> key.key.equals(input.answers.get(key.id).selectedKey)).count();
        BigDecimal score = BigDecimal.valueOf(correct * 10L)
                .divide(BigDecimal.valueOf(keys.size()), 2, RoundingMode.HALF_UP);
        jdbc.update("""
                INSERT INTO quiz_attempts (attempt_id, user_id, quiz_id, request_hash, correct_count, total_count, score)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, input.id, owner, input.quizId, input.hash, correct, keys.size(), score);
        jdbc.batchUpdate("""
                INSERT INTO quiz_answers (attempt_id, quiz_id, question_id, selected_key, is_correct,
                                          display_position, option_order)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, keys.stream().map(key -> {
            SubmittedAnswer answer = input.answers.get(key.id);
            return new Object[]{input.id, input.quizId, key.id, answer.selectedKey,
                    key.key.equals(answer.selectedKey), answer.position, answer.optionOrder};
        }).toList());
        Stored stored = find(input.id);
        plans.recordCompletion(owner, TaskType.QUIZ, input.id, input.quizId, null, stored.summary().submittedAt());
        return result(input.id, stored);
    }

    private QuizResult result(String id, Stored attempt) {
        var review = jdbc.query("""
                SELECT q.*, a.selected_key, a.is_correct, a.option_order
                FROM quiz_answers a
                JOIN quiz_questions q ON q.quiz_id = a.quiz_id AND q.id = a.question_id
                WHERE a.attempt_id = ? ORDER BY COALESCE(a.display_position, q.position)
                """, (row, index) -> new ReviewItem(row.getLong("id"), row.getString("prompt"),
                QuizController.options(row), row.getString("selected_key"), row.getString("correct_key"),
                row.getBoolean("is_correct"), row.getString("explanation"), row.getString("option_order")), id);
        QuizHistoryItem summary = attempt.summary;
        return new QuizResult(summary.type, summary.attemptId, summary.quizId, summary.quizTitle, summary.score,
                summary.correctCount, summary.totalCount, summary.submittedAt, review);
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Bài nộp Quiz không hợp lệ.");
    }

    private record AnswerKey(long id, String key) {}
    private record Stored(long owner, String hash, QuizHistoryItem summary) {}

    private static String parseId(String raw) {
        try {
            UUID uuid = UUID.fromString(raw);
            if (uuid.toString().equalsIgnoreCase(raw)) return uuid.toString();
        } catch (IllegalArgumentException error) {
            throw invalid();
        }
        throw invalid();
    }

    private record SubmittedAnswer(String selectedKey, Integer position, String optionOrder) {}

    private record Submission(String id, long quizId, Map<Long, SubmittedAnswer> answers, String hash) {
        static Submission parse(JsonNode body) {
            JsonNode attemptId = body.path("attemptId");
            if (!attemptId.isString()) throw invalid();
            String canonicalId = parseId(attemptId.asString());
            long quizId = positiveId(body.path("quizId"));
            JsonNode values = body.path("answers");
            if (!values.isArray() || values.isEmpty()) throw invalid();
            boolean hasDisplayOrder = values.get(0).has("optionOrder");
            Map<Long, SubmittedAnswer> answers = new TreeMap<>();
            int position = 0;
            for (JsonNode answer : values) {
                position++;
                long id = positiveId(answer.path("questionId"));
                JsonNode selected = answer.path("selectedKey");
                String key = selected.isString() ? selected.asString() : null;
                if ((!selected.isNull() && (key == null || !key.matches("[ABCD]"))) || answers.containsKey(id)) {
                    throw invalid();
                }
                if (answer.has("optionOrder") != hasDisplayOrder) throw invalid();
                String order = null;
                if (hasDisplayOrder) {
                    JsonNode optionOrder = answer.path("optionOrder");
                    if (!optionOrder.isString()) throw invalid();
                    order = optionOrder.asString();
                    if (!order.matches("[ABCD]{4}") || order.chars().distinct().count() != 4) throw invalid();
                }
                answers.put(id, new SubmittedAnswer(key, hasDisplayOrder ? position : null, order));
            }
            // Keep the original answer hash so queued retries from earlier clients still replay.
            StringBuilder canonical = new StringBuilder().append(quizId).append('\n');
            answers.forEach((questionId, answer) -> canonical.append(questionId).append(':')
                    .append(answer.selectedKey == null ? "-" : answer.selectedKey).append('\n'));
            try {
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
                return new Submission(canonicalId, quizId, answers, hash);
            } catch (NoSuchAlgorithmException error) {
                throw new IllegalStateException(error);
            }
        }

        private static long positiveId(JsonNode value) {
            if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong() <= 0) throw invalid();
            return value.asLong();
        }
    }

    public static final class Conflict extends RuntimeException {}
    public record QuizHistoryItem(String type, String attemptId, long quizId, String quizTitle, BigDecimal score,
                                  int correctCount, int totalCount, Instant submittedAt) {}
    public record QuizResult(String type, String attemptId, long quizId, String quizTitle, BigDecimal score,
                             int correctCount, int totalCount, Instant submittedAt, List<ReviewItem> review) {}
    public record ReviewItem(long questionId, String prompt, List<QuizOption> options, String selectedKey,
                             String correctKey, boolean isCorrect, String explanation,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String optionOrder) {}
}
