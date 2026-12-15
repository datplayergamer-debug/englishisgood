package stu.edu.vn.englishbackend.story;

import stu.edu.vn.englishbackend.daily.DailyPlanService;
import stu.edu.vn.englishbackend.daily.DailyPlanService.TaskType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import static stu.edu.vn.englishbackend.story.StoryDtos.*;

@Service
public class StoryAttemptService {
    private static final String HISTORY = """
            SELECT a.attempt_id, a.story_id, s.topic_id, s.title, a.mode, a.score,
                   a.correct_count, a.total_count, a.submitted_at
            FROM story_attempts a JOIN stories s ON s.id=a.story_id
            WHERE a.user_id=?
            """;
    private static final RowMapper<HistoryItem> HISTORY_ROW = (row, index) -> new HistoryItem(
            "STORY", row.getString("attempt_id"), row.getLong("story_id"), row.getLong("topic_id"),
            row.getString("title"), Mode.valueOf(row.getString("mode")), row.getBigDecimal("score"),
            row.getInt("correct_count"), row.getInt("total_count"),
            row.getObject("submitted_at", LocalDateTime.class).toInstant(ZoneOffset.UTC));

    public List<HistoryItem> history(long owner) {
        return jdbc.query(HISTORY + "ORDER BY a.submitted_at DESC, a.attempt_id DESC", HISTORY_ROW, owner);
    }

    @Transactional(readOnly = true)
    public HistoryDetail detail(long owner, String id) {
        String attemptId = canonicalId(id);
        HistoryItem summary = jdbc.query(HISTORY + "AND a.attempt_id=?", HISTORY_ROW, owner, attemptId)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new HistoryDetail(summary, review(attemptId));
    }

    public record HistoryItem(String type, String attemptId, long storyId, long topicId, String storyTitle,
                              Mode mode, BigDecimal score, int correctCount, int totalCount, Instant submittedAt) {}
    public record HistoryDetail(HistoryItem summary, List<ReviewItem> review) {}

    private final JdbcTemplate jdbc;
    private final StoryService stories;
    private final TransactionTemplate transaction;
    private final DailyPlanService plans;

    public StoryAttemptService(JdbcTemplate jdbc, StoryService stories, PlatformTransactionManager manager, DailyPlanService plans) {
        this.jdbc = jdbc;
        this.plans = plans;
        this.stories = stories;
        this.transaction = new TransactionTemplate(manager);
    }

    public StoryResult submit(long owner, JsonNode body) {
        Submission input = Submission.parse(body);
        try {
            return transaction.execute(status -> {
                plans.lockOwner(owner);
                Stored existing = find(input.id());
                return existing == null ? gradeAndSave(owner, input) : replay(owner, input, existing);
            });
        } catch (DuplicateKeyException race) {
            return transaction.execute(status -> {
                plans.lockOwner(owner);
                Stored existing = find(input.id());
                if (existing == null) throw race;
                return replay(owner, input, existing);
            });
        }
    }

    private StoryResult gradeAndSave(long owner, Submission input) {
        var keys = stories.published(input.storyId()).keys();
        if (keys.size() != input.answers().size()
                || keys.stream().anyMatch(key -> !input.answers().containsKey(key.id()))) {
            throw invalid();
        }
        var review = keys.stream().map(key -> {
            String text = input.answers().get(key.id());
            return new ReviewItem(key.id(), text, key.answer(), key.answer().equalsIgnoreCase(text), key.vocabularyId());
        }).toList();
        int correct = (int) review.stream().filter(item -> item != null && item.isCorrect()).count();
        BigDecimal score = BigDecimal.valueOf(correct * 10L)
                .divide(BigDecimal.valueOf(keys.size()), 2, RoundingMode.HALF_UP);
        jdbc.update("""
                INSERT INTO story_attempts (attempt_id,user_id,story_id,mode,request_hash,correct_count,total_count,score)
                VALUES (?,?,?,?,?,?,?,?)
                """, input.id(), owner, input.storyId(), input.mode().name(), input.hash(), correct, keys.size(), score);
        jdbc.batchUpdate("""
                INSERT INTO story_answers (attempt_id,story_id,keyword_id,submitted_text,is_correct) VALUES (?,?,?,?,?)
                """, review.stream().map(item -> new Object[]{input.id(), input.storyId(), item.blankId(),
                item.submittedText(), item.isCorrect()}).toList());
        var submittedAt = jdbc.queryForObject("SELECT submitted_at FROM story_attempts WHERE attempt_id=?",
                LocalDateTime.class, input.id()).toInstant(ZoneOffset.UTC);
        plans.recordCompletion(owner, TaskType.STORY, input.id(), input.storyId(), input.mode().name(), submittedAt);
        return new StoryResult(input.id(), input.storyId(), input.mode(), score, correct, keys.size(), review);
    }

    private Stored find(String id) {
        return jdbc.query("""
                SELECT user_id, story_id, mode, request_hash, score, correct_count, total_count
                FROM story_attempts WHERE attempt_id=?
                """, (row, index) -> new Stored(row.getLong("user_id"), row.getLong("story_id"),
                Mode.valueOf(row.getString("mode")), row.getString("request_hash"), row.getBigDecimal("score"),
                row.getInt("correct_count"), row.getInt("total_count")), id).stream().findFirst().orElse(null);
    }

    private StoryResult replay(long owner, Submission input, Stored existing) {
        if (owner != existing.owner()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!existing.hash().equals(input.hash())) throw new Conflict();
        return new StoryResult(input.id(), existing.storyId(), existing.mode(), existing.score(),
                existing.correct(), existing.total(), review(input.id()));
    }

    private List<ReviewItem> review(String attemptId) {
        return jdbc.query("""
                SELECT k.id, k.vocabulary_id, k.answer_form, a.submitted_text, a.is_correct
                FROM story_answers a JOIN story_keywords k ON k.id=a.keyword_id AND k.story_id=a.story_id
                WHERE a.attempt_id=? ORDER BY k.blank_number
                """, (row, index) -> new ReviewItem(row.getLong("id"), row.getString("submitted_text"),
                row.getString("answer_form"), row.getBoolean("is_correct"), row.getLong("vocabulary_id")), attemptId);
    }

    private static String canonicalId(String id) {
        try {
            String canonical = UUID.fromString(id).toString();
            if (canonical.equalsIgnoreCase(id)) return canonical;
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
        throw invalid();
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Bài nộp truyện không hợp lệ.");
    }

    private record Stored(long owner, long storyId, Mode mode, String hash, BigDecimal score, int correct, int total) {}

    private record Submission(String id, long storyId, Mode mode, Map<Long, String> answers, String hash) {
        static Submission parse(JsonNode body) {
            String id = canonicalId(body.path("attemptId").asString(""));
            long storyId = positiveId(body.path("storyId"));
            Mode mode = Mode.parse(body.path("mode").asString(""));
            JsonNode values = body.path("answers");
            if (!values.isArray() || values.isEmpty()) throw invalid();
            Map<Long, String> answers = new TreeMap<>();
            for (JsonNode answer : values) {
                long blankId = positiveId(answer.path("blankId"));
                JsonNode value = answer.path("text");
                if (answers.containsKey(blankId) || (!value.isNull() && !value.isString())) throw invalid();
                String text = value.isNull() ? "" : value.asString().strip();
                if (text.codePointCount(0, text.length()) > 120 || !StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
                    throw invalid();
                }
                answers.put(blankId, text.isEmpty() ? null : text);
            }
            return new Submission(id, storyId, mode, answers, hash(storyId, mode, answers));
        }

        private static long positiveId(JsonNode value) {
            if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong() <= 0) throw invalid();
            return value.asLong();
        }

        private static String hash(long storyId, Mode mode, Map<Long, String> answers) {
            var canonical = new StringBuilder().append(storyId).append(':').append(mode).append('\n');
            answers.forEach((id, text) -> {
                canonical.append(id).append(':');
                if (text != null) canonical.append(text.length()).append(':').append(text);
                canonical.append('\n');
            });
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    public static final class Conflict extends RuntimeException {}
}
