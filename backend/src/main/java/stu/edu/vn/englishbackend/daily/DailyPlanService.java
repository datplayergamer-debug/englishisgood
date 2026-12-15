package stu.edu.vn.englishbackend.daily;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import stu.edu.vn.englishbackend.items.StreakFreezeService;
import stu.edu.vn.englishbackend.settings.LearningSettings;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class DailyPlanService {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    public enum Difficulty {
        EASY(1, 1, "EASY"), MEDIUM(2, 1, null), HARD(3, 2, "HARD");

        final int flashcardsAndQuizzes;
        final int stories;
        final String storyMode;

        Difficulty(int flashcardsAndQuizzes, int stories, String storyMode) {
            this.flashcardsAndQuizzes = flashcardsAndQuizzes;
            this.stories = stories;
            this.storyMode = storyMode;
        }
    }

    public enum TaskType {
        FLASHCARD("""
                SELECT t.id AS target_id, t.id AS topic_id FROM topics t WHERE t.status='PUBLISHED'
                AND EXISTS (SELECT 1 FROM vocabulary v WHERE v.topic_id=t.id AND v.status='PUBLISHED')
                """),
        QUIZ("""
                SELECT q.id AS target_id, q.topic_id FROM quizzes q JOIN topics t ON t.id=q.topic_id
                WHERE t.status='PUBLISHED' AND q.status='PUBLISHED'
                AND EXISTS (SELECT 1 FROM quiz_questions x WHERE x.quiz_id=q.id)
                """),
        STORY("""
                SELECT s.id AS target_id, s.topic_id FROM stories s JOIN topics t ON t.id=s.topic_id
                WHERE t.status='PUBLISHED' AND s.status='PUBLISHED'
                """);

        final String targets;

        TaskType(String targets) { this.targets = targets; }
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final ObjectMapper json;
    private final StreakFreezeService freeze;
    private final LearningSettings settings;

    public DailyPlanService(JdbcTemplate jdbc, Clock clock, ObjectMapper json, StreakFreezeService freeze,
                            LearningSettings settings) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.json = json;
        this.freeze = freeze;
        this.settings = settings;
    }

    @Transactional
    public DailyPlan today(long owner) {
        lockOwner(owner);
        Instant now = clock.instant();
        freeze.settleClosedDays(owner, now);
        return snapshot(ensurePlan(owner, learningDate(now), true));
    }

    @Transactional
    public DailyPlan upgrade(long owner, long planId, Difficulty difficulty) {
        lockOwner(owner);
        var plan = jdbc.query("""
                SELECT plan_date, difficulty FROM daily_plans WHERE user_id=? AND id=?
                """, (row, index) -> new PlanLevel(row.getObject("plan_date", LocalDate.class),
                Difficulty.valueOf(row.getString("difficulty"))), owner, planId).stream().findFirst()
                .orElseThrow(DailyPlanService::missing);
        if (!plan.date().equals(learningDate(clock.instant())) || difficulty.ordinal() < plan.difficulty().ordinal()) {
            throw conflict("Chỉ có thể nâng mức phiếu của ngày hôm nay.");
        }
        refreshUnavailableTasks(planId);
        if (difficulty != plan.difficulty()) {
            configureTasks(owner, planId, difficulty, true);
            jdbc.update("UPDATE daily_plans SET difficulty=?, completed_at=NULL WHERE id=?", difficulty.name(), planId);
        }
        return snapshot(planId);
    }

    // Acquire before reading attempts so every writer for an account uses the same lock order.
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockOwner(long owner) {
        if (jdbc.queryForList("SELECT id FROM users WHERE id=? FOR UPDATE", Long.class, owner).isEmpty()) {
            throw missing();
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCompletion(long owner, TaskType type, String eventId, long targetId, String mode, Instant at) {
        if (jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM point_transactions WHERE user_id=? AND event_type=? AND event_id=?)
                """, Boolean.class, owner, type.name(), eventId)) return;
        Long planId = ensurePlan(owner, learningDate(at), false);
        if (planId == null) return;
        var task = jdbc.queryForList("""
                SELECT id FROM daily_tasks
                WHERE plan_id=? AND task_type=? AND target_id=? AND completed_at IS NULL
                    AND (story_mode IS NULL OR story_mode=?)
                ORDER BY slot_number LIMIT 1
                """, Long.class, planId, type.name(), targetId, mode).stream().findFirst();
        if (task.isEmpty()) {
            awardExtra(owner, planId, type, eventId, at);
            return;
        }

        int taskPoints = rules(jdbc.queryForObject("SELECT rules FROM daily_plans WHERE id=?", String.class, planId)).taskPoints();
        long taskId = task.get();
        jdbc.update("UPDATE daily_tasks SET completed_at=? WHERE id=?", utc(at), taskId);
        jdbc.update("""
                INSERT INTO point_transactions (user_id,plan_id,delta,reason,source_type,source_id,event_type,event_id,created_at)
                VALUES (?,?,?,'TASK_COMPLETED','TASK',?,?,?,?)
                """, owner, planId, taskPoints, Long.toString(taskId), type.name(), eventId, utc(at));
        completeIfReady(owner, planId, at);
    }

    private void completeIfReady(long owner, long planId, Instant at) {
        var plan = snapshot(planId);
        if (plan.completedAt() != null || plan.activeSeconds() < plan.requiredSeconds()
                || plan.tasks().stream().anyMatch(task -> task.completedAt() == null)) return;

        int streak = plan.streakCount();
        if (streak == 0) streak = freeze.previousStreak(owner, plan.date()) + 1;
        int basePoints = plan.options().get(plan.difficulty().ordinal()).basePoints();
        int target = (basePoints * streakTenths(streak) + 5) / 10;
        int alreadyAwarded = jdbc.queryForObject("""
                SELECT COALESCE(SUM(delta),0) FROM point_transactions
                WHERE plan_id=? AND reason IN ('TASK_COMPLETED','PLAN_COMPLETED')
                """, Integer.class, planId);
        jdbc.update("""
                INSERT INTO point_transactions (user_id,plan_id,delta,reason,source_type,source_id,created_at)
                VALUES (?,?,?,'PLAN_COMPLETED','PLAN',?,?)
                """, owner, planId, target - alreadyAwarded, planId + ":" + plan.difficulty().name(), utc(at));
        jdbc.update("UPDATE daily_plans SET completed_at=?, streak_count=? WHERE id=?", utc(at), streak, planId);
    }

    private static int streakTenths(int streak) {
        if (streak >= 30) return 20;
        if (streak >= 14) return 15;
        if (streak >= 7) return 12;
        return 10;
    }

    private void awardExtra(long owner, long planId, TaskType type, String eventId, Instant at) {
        var plan = snapshot(planId);
        if (plan.completedAt() == null) return;
        int[] previous = jdbc.queryForObject("""
                SELECT COUNT(*), COALESCE(SUM(delta),0) FROM point_transactions
                WHERE plan_id=? AND reason='EXTRA_STUDY'
                """, (row, index) -> new int[]{row.getInt(1), row.getInt(2)}, planId);
        int delta = Math.min(previous[0] < 3 ? 10 : 5, Math.max(0, plan.options().get(plan.difficulty().ordinal()).extraCap() - previous[1]));
        // Keep eligible events at the cap so their order survives a later upgrade.
        jdbc.update("""
                INSERT INTO point_transactions (user_id,plan_id,delta,reason,source_type,source_id,event_type,event_id,created_at)
                VALUES (?,?,?,'EXTRA_STUDY',?,?,?,?,?)
                """, owner, planId, delta, type.name(), eventId, type.name(), eventId, utc(at));
    }

    @Transactional
    public StudyStart startStudy(long owner, UUID id) {
        lockOwner(owner);
        var session = studySession(id, false);
        if (session == null) {
            var now = utc(clock.instant().truncatedTo(ChronoUnit.MILLIS));
            jdbc.update("UPDATE daily_study_sessions SET active_owner=NULL WHERE active_owner=?", owner);
            jdbc.update("""
                    INSERT INTO daily_study_sessions (id,user_id,started_at,last_received_at,active_owner)
                    VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE id=id
                    """, id.toString(), owner, now, now, owner);
            session = studySession(id, true);
        }
        if (session.owner() != owner) throw missing();
        return new StudyStart(id, session.startedAt());
    }

    @Transactional
    public void heartbeat(long owner, UUID id, long sequence) {
        lockOwner(owner);
        var session = studySession(id, false);
        if (session == null || session.owner() != owner) throw missing();
        if (sequence <= session.sequence()) return;
        if (!session.active()) throw conflict("Phiên học này đã được thay thế.");

        Instant received = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        Instant previous = session.lastReceivedAt();
        Instant nextAnchor = received.isAfter(previous) ? received : previous;
        jdbc.update("UPDATE daily_study_sessions SET last_received_at=?,last_sequence=? WHERE id=?",
                utc(nextAnchor), sequence, id.toString());
        if (!received.isAfter(previous) || Duration.between(previous, received).compareTo(Duration.ofSeconds(30)) > 0) return;

        var date = learningDate(previous);
        Instant boundary = date.plusDays(1).atStartOfDay(VIETNAM).toInstant();
        if (received.isBefore(boundary)) {
            addStudyTime(owner, date, previous, received, received);
        } else {
            addStudyTime(owner, date, previous, boundary, boundary.minusMillis(1));
            if (received.isAfter(boundary)) addStudyTime(owner, date.plusDays(1), boundary, received, received);
        }
    }

    private void addStudyTime(long owner, LocalDate date, Instant start, Instant end, Instant creditedAt) {
        Long planId = ensurePlan(owner, date, false);
        if (planId == null) return;
        jdbc.update("UPDATE daily_plans SET active_millis=active_millis+? WHERE id=?",
                Duration.between(start, end).toMillis(), planId);
        completeIfReady(owner, planId, creditedAt);
    }

    private StudySession studySession(UUID id, boolean current) {
        String sql = "SELECT * FROM daily_study_sessions WHERE id=?";
        return jdbc.query(current ? sql + " FOR UPDATE" : sql, (row, index) -> new StudySession(
                row.getLong("user_id"), instant(row.getObject("started_at", LocalDateTime.class)),
                instant(row.getObject("last_received_at", LocalDateTime.class)),
                row.getLong("last_sequence"), row.getObject("active_owner") != null),
                id.toString()).stream().findFirst().orElse(null);
    }

    @Transactional
    public Flashcards startFlashcards(long owner, UUID sessionId, long topicId) {
        lockOwner(owner);
        var saved = flashcardSession(sessionId, false);
        if (saved != null) return replayFlashcards(owner, sessionId, topicId, saved);
        var ids = jdbc.queryForList("""
                SELECT v.id FROM vocabulary v JOIN topics t ON t.id=v.topic_id
                WHERE t.id=? AND t.status='PUBLISHED' AND v.status='PUBLISHED' ORDER BY v.id
                """, Long.class, topicId);
        if (ids.isEmpty()) throw missing();
        jdbc.update("""
                INSERT INTO daily_flashcard_sessions (id,user_id,topic_id,vocabulary_ids) VALUES (?,?,?,?)
                ON DUPLICATE KEY UPDATE id=id
                """, sessionId.toString(), owner, topicId, json.writeValueAsString(ids));
        return replayFlashcards(owner, sessionId, topicId, flashcardSession(sessionId, true));
    }

    @Transactional
    public FlashcardCompletion finishFlashcards(long owner, UUID sessionId, List<Long> reviewed) {
        lockOwner(owner);
        var session = flashcardSession(sessionId, false);
        requireOwner(owner, session);
        boolean matches = session.ids().size() == reviewed.size()
                && new HashSet<>(session.ids()).equals(new HashSet<>(reviewed));
        if (!matches) {
            if (session.completedAt() != null) throw conflict("Mã phiên đã dùng cho bộ thẻ khác.");
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Danh sách thẻ không khớp với phiên học.");
        }
        if (session.completedAt() != null) return new FlashcardCompletion(sessionId, session.completedAt());
        Instant at = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        jdbc.update("UPDATE daily_flashcard_sessions SET completed_at=? WHERE id=?", utc(at), sessionId.toString());
        recordCompletion(owner, TaskType.FLASHCARD, sessionId.toString(), session.topicId(), null, at);
        return new FlashcardCompletion(sessionId, at);
    }

    public long earnedXp(long owner) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(delta),0) FROM point_transactions WHERE user_id=? AND delta>0
                """, Long.class, owner);
    }

    public List<PointTransaction> points(long owner, Long beforeId, int limit) {
        return jdbc.query("""
                SELECT id,plan_id,delta,reason,source_type,source_id,created_at FROM point_transactions
                WHERE user_id=? AND delta<>0 AND (? IS NULL OR id<?) ORDER BY id DESC LIMIT ?
                """, (row, index) -> new PointTransaction(row.getLong("id"), row.getObject("plan_id", Long.class),
                row.getInt("delta"), row.getString("reason"), row.getString("source_type"), row.getString("source_id"),
                instant(row.getObject("created_at", LocalDateTime.class))), owner, beforeId, beforeId, limit);
    }

    private Long ensurePlan(long owner, LocalDate date, boolean required) {
        var existing = jdbc.queryForList("SELECT id FROM daily_plans WHERE user_id=? AND plan_date=?",
                Long.class, owner, date);
        if (!existing.isEmpty()) {
            long id = existing.getFirst();
            refreshUnavailableTasks(id);
            return id;
        }
        if (!catalogAvailable()) {
            if (required) throw conflict("Chưa đủ nội dung công khai để tạo phiếu ngày.");
            return null;
        }
        var rules = settings.current().settings().daily();
        jdbc.update("INSERT INTO daily_plans (user_id,plan_date,difficulty,rules) VALUES (?,?,'EASY',?)",
                owner, date, json.writeValueAsString(rules));
        long id = jdbc.queryForObject("SELECT id FROM daily_plans WHERE user_id=? AND plan_date=?", Long.class, owner, date);
        configureTasks(owner, id, Difficulty.EASY, false);
        return id;
    }

    private void refreshUnavailableTasks(long planId) {
        refreshStoryTasks(planId);
        replaceDeletedTargets(planId, TaskType.QUIZ, """
                JOIN quizzes q ON q.id=d.target_id JOIN topics t ON t.id=q.topic_id
                WHERE (q.deleted_at IS NOT NULL OR t.deleted_at IS NOT NULL)
                """);
        replaceDeletedTargets(planId, TaskType.FLASHCARD, """
                JOIN topics t ON t.id=d.target_id
                WHERE (t.deleted_at IS NOT NULL OR (
                    EXISTS (SELECT 1 FROM vocabulary v WHERE v.topic_id=t.id AND v.deleted_at IS NOT NULL)
                    AND NOT EXISTS (SELECT 1 FROM vocabulary v WHERE v.topic_id=t.id AND v.status='PUBLISHED')
                ))
                """);
    }

    private void replaceDeletedTargets(long planId, TaskType type, String deletedTargets) {
        var tasks = jdbc.query("""
                SELECT d.id, t.id AS topic_id FROM daily_tasks d
                """ + deletedTargets + """
                AND d.plan_id=? AND d.task_type=? AND d.completed_at IS NULL
                """, (row, index) -> Map.entry(row.getLong("id"), row.getLong("topic_id")), planId, type.name());
        for (var task : tasks) {
            var choices = jdbc.queryForList("""
                    SELECT a.target_id FROM (%s) a
                    ORDER BY EXISTS (SELECT 1 FROM daily_tasks used
                        WHERE used.plan_id=? AND used.task_type=? AND used.target_id=a.target_id),
                        (a.topic_id=?) DESC, a.target_id
                    LIMIT 1
                    """.formatted(type.targets), Long.class, planId, type.name(), task.getValue());
            if (!choices.isEmpty()) {
                jdbc.update("UPDATE daily_tasks SET target_id=? WHERE id=?", choices.getFirst(), task.getKey());
            }
        }
    }

    private void refreshStoryTasks(long planId) {
        var unavailable = jdbc.query("""
                SELECT d.id, d.target_id FROM daily_tasks d
                JOIN stories s ON s.id=d.target_id JOIN topics t ON t.id=s.topic_id
                WHERE d.plan_id=? AND d.task_type='STORY' AND d.completed_at IS NULL
                  AND (s.status<>'PUBLISHED' OR t.status<>'PUBLISHED')
                """, (row, index) -> Map.entry(row.getLong("id"), row.getLong("target_id")), planId);
        for (var task : unavailable) {
            var choices = jdbc.queryForList("""
                    SELECT s.id FROM stories s JOIN topics t ON t.id=s.topic_id
                    JOIN stories previous ON previous.id=?
                    WHERE s.status='PUBLISHED' AND t.status='PUBLISHED'
                    ORDER BY (s.replaces_story_id <=> previous.id) DESC, (s.topic_id=previous.topic_id) DESC, s.id
                    LIMIT 1
                    """, Long.class, task.getValue());
            if (!choices.isEmpty()) {
                jdbc.update("UPDATE daily_tasks SET target_id=? WHERE id=?", choices.getFirst(), task.getKey());
            }
        }
    }

    private boolean catalogAvailable() {
        for (TaskType type : TaskType.values()) {
            if (jdbc.queryForList("SELECT 1 FROM (" + type.targets + ") available LIMIT 1", Integer.class).isEmpty()) return false;
        }
        return true;
    }

    private List<Long> rankedTargets(long owner, TaskType type) {
        return jdbc.queryForList("""
                WITH recent AS (
                    SELECT activity.topic_id FROM (
                        SELECT topic_id, completed_at AS studied_at
                        FROM daily_flashcard_sessions WHERE user_id=? AND completed_at IS NOT NULL
                        UNION ALL
                        SELECT q.topic_id, a.submitted_at FROM quiz_attempts a
                        JOIN quizzes q ON q.id=a.quiz_id WHERE a.user_id=?
                        UNION ALL
                        SELECT s.topic_id, a.submitted_at FROM story_attempts a
                        JOIN stories s ON s.id=a.story_id WHERE a.user_id=?
                    ) activity
                    JOIN topics t ON t.id=activity.topic_id AND t.status='PUBLISHED'
                    ORDER BY activity.studied_at DESC, activity.topic_id LIMIT 1
                ), saved AS (
                    SELECT v.topic_id, COUNT(*) AS word_count FROM notebook_entries n
                    JOIN vocabulary v ON v.id=n.vocabulary_id AND v.status='PUBLISHED'
                    WHERE n.user_id=? GROUP BY v.topic_id
                )
                SELECT available.target_id FROM (%s) available
                LEFT JOIN recent ON recent.topic_id=available.topic_id
                LEFT JOIN saved ON saved.topic_id=available.topic_id
                ORDER BY (recent.topic_id IS NOT NULL) DESC, COALESCE(saved.word_count, 0) DESC, available.target_id
                LIMIT 3
                """.formatted(type.targets), Long.class, owner, owner, owner, owner);
    }

    private void configureTasks(long owner, long id, Difficulty difficulty, boolean upgrading) {
        var tasks = tasks(id);
        int nextSlot = tasks.size() + 1;
        for (TaskType type : TaskType.values()) {
            var existing = tasks.stream().filter(task -> task.type() == type).toList();
            int required = type == TaskType.STORY ? difficulty.stories : difficulty.flashcardsAndQuizzes;
            String mode = type == TaskType.STORY ? difficulty.storyMode : null;
            if (upgrading && type == TaskType.STORY) {
                jdbc.update("UPDATE daily_tasks SET story_mode=? WHERE plan_id=? AND task_type='STORY' AND completed_at IS NULL", mode, id);
            }
            if (existing.size() >= required) continue;
            var targets = rankedTargets(owner, type);
            if (targets.isEmpty()) throw conflict("Chưa đủ nội dung công khai để thêm nhiệm vụ.");
            var used = new HashSet<>(existing.stream().map(DailyTask::targetId).toList());
            for (int index = existing.size(); index < required; index++) {
                long target = targets.stream().filter(candidate -> !used.contains(candidate)).findFirst()
                        .orElse(targets.get(index % targets.size()));
                used.add(target);
                jdbc.update("""
                        INSERT INTO daily_tasks (plan_id,slot_number,task_type,target_id,story_mode)
                        VALUES (?,?,?,?,?)
                        """, id, nextSlot++, type.name(), target, mode);
            }
        }
    }

    private DailyPlan snapshot(long id) {
        var tasks = tasks(id);
        return jdbc.queryForObject("""
                SELECT p.*, (SELECT COALESCE(SUM(delta),0) FROM point_transactions WHERE plan_id=p.id) AS earned
                FROM daily_plans p WHERE p.id=?
                """, (row, index) -> {
            Difficulty difficulty = Difficulty.valueOf(row.getString("difficulty"));
            Instant completedAt = instant(row.getObject("completed_at", LocalDateTime.class));
            var options = options(rules(row.getString("rules")));
            return new DailyPlan(id, row.getObject("plan_date", LocalDate.class), difficulty,
                    options.get(difficulty.ordinal()).minutes() * 60,
                    (int) (row.getLong("active_millis") / 1000), tasks, completedAt == null ? "IN_PROGRESS" : "COMPLETED",
                    completedAt, row.getInt("streak_count"), row.getInt("earned"), options);
        }, id);
    }

    private LearningSettings.Daily rules(String stored) {
        return stored == null ? LearningSettings.originalDaily() : json.readValue(stored, LearningSettings.Daily.class);
    }

    private static List<PlanOption> options(LearningSettings.Daily rules) {
        var levels = rules.levels();
        return java.util.Arrays.stream(Difficulty.values()).map(difficulty -> {
            var level = levels.get(difficulty.ordinal());
            int tasks = 2 * difficulty.flashcardsAndQuizzes + difficulty.stories;
            return new PlanOption(level.minutes(), tasks * rules.taskPoints() + level.completionBonus(), level.extraCap());
        }).toList();
    }

    private List<DailyTask> tasks(long id) {
        return jdbc.query("""
                SELECT d.*, COALESCE(q.topic_id,s.topic_id,d.target_id) AS topic_id,
                       COALESCE(q.title,s.title,t.name) AS target_title
                FROM daily_tasks d
                LEFT JOIN quizzes q ON d.task_type='QUIZ' AND q.id=d.target_id
                LEFT JOIN stories s ON d.task_type='STORY' AND s.id=d.target_id
                LEFT JOIN topics t ON d.task_type='FLASHCARD' AND t.id=d.target_id
                WHERE d.plan_id=? ORDER BY d.slot_number
                """,
                (row, index) -> new DailyTask(row.getLong("id"), row.getInt("slot_number"),
                        TaskType.valueOf(row.getString("task_type")), row.getLong("target_id"),
                        row.getLong("topic_id"), row.getString("target_title"), row.getString("story_mode"), instant(row.getObject("completed_at", LocalDateTime.class))), id);
    }

    private FlashcardSession flashcardSession(UUID id, boolean current) {
        String sql = "SELECT * FROM daily_flashcard_sessions WHERE id=?";
        return jdbc.query(current ? sql + " FOR UPDATE" : sql,
                (row, index) -> new FlashcardSession(row.getLong("user_id"), row.getLong("topic_id"),
                        json.readValue(row.getString("vocabulary_ids"), new TypeReference<List<Long>>() {}),
                        instant(row.getObject("completed_at", LocalDateTime.class))), id.toString()).stream().findFirst().orElse(null);
    }

    private static Flashcards replayFlashcards(long owner, UUID id, long topicId, FlashcardSession session) {
        requireOwner(owner, session);
        if (session.topicId() != topicId) throw conflict("Mã phiên đã dùng cho chủ đề khác.");
        return new Flashcards(id, topicId, session.ids());
    }

    private static void requireOwner(long owner, FlashcardSession session) {
        if (session == null || session.owner() != owner) throw missing();
    }

    private static LocalDate learningDate(Instant at) { return at.atZone(VIETNAM).toLocalDate(); }
    private static LocalDateTime utc(Instant value) { return LocalDateTime.ofInstant(value, ZoneOffset.UTC); }
    private static Instant instant(LocalDateTime value) { return value == null ? null : value.toInstant(ZoneOffset.UTC); }
    private static ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
    private static Conflict conflict(String message) { return new Conflict(message); }

    public static class Conflict extends RuntimeException {
        Conflict(String message) { super(message); }
    }

    private record StudySession(long owner, Instant startedAt, Instant lastReceivedAt, long sequence, boolean active) {}
    public record StudyStart(UUID sessionId, Instant startedAt) {}

    private record PlanLevel(LocalDate date, Difficulty difficulty) {}
    private record FlashcardSession(long owner, long topicId, List<Long> ids, Instant completedAt) {}
    public record Flashcards(UUID sessionId, long topicId, List<Long> vocabularyIds) {}
    public record FlashcardCompletion(UUID eventId, Instant completedAt) {}
    public record DailyTask(long id, int slotNumber, TaskType type, long targetId, long topicId, String targetTitle, String storyMode, Instant completedAt) {}
    public record PlanOption(int minutes, int basePoints, int extraCap) {}
    public record DailyPlan(long id, LocalDate date, Difficulty difficulty, int requiredSeconds, int activeSeconds,
                            List<DailyTask> tasks, String status, Instant completedAt, int streakCount, int earnedPoints, List<PlanOption> options) {}
    public record PointTransaction(long id, Long planId, int delta, String reason, String sourceType,
                                   String sourceId, Instant createdAt) {}
}
