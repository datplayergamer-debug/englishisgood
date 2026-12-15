package stu.edu.vn.improveyoureng.ui.daily;

import android.os.Handler;
import android.os.Looper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlan.*;

public final class MockDailyRepository implements DailyRepository {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private final Handler main = new Handler(Looper.getMainLooper());
    private long owner;
    private long planId;
    private LocalDate day;
    private Difficulty difficulty;
    private int seconds;
    private UUID session;
    private long sequence;
    private final List<Task> tasks = new ArrayList<>();
    private final List<Point> points = new ArrayList<>();
    private Instant completed;
    private final Set<UUID> attempts = new HashSet<>();

    @Override public Request today(long account, Callback<DailyPlan> callback) {
        return respond(callback, () -> { prepare(account); return snapshot(); });
    }

    @Override public Request upgrade(long account, long id, Difficulty level, Callback<DailyPlan> callback) {
        return respond(callback, () -> {
            prepare(account);
            if (id == planId && level.ordinal() > difficulty.ordinal()) {
                difficulty = level;
                completed = null;
                addTasks();
            }
            return snapshot();
        });
    }

    @Override public Request points(long account, Callback<List<Point>> callback) {
        return respond(callback, () -> {
            prepare(account);
            var result = new ArrayList<>(points);
            Collections.reverse(result);
            return result;
        });
    }

    @Override public Request earnedXp(long account, Callback<Long> callback) {
        return respond(callback, () -> {
            prepare(account);
            return points.stream().mapToLong(point -> Math.max(0, point.delta)).sum();
        });
    }

    @Override public void start(long account, UUID id) {
        prepare(account);
        session = id;
        sequence = 0;
    }

    @Override public void heartbeat(long account, UUID id, long number) {
        prepare(account);
        if (!id.equals(session) || number <= sequence) return;
        sequence = number;
        seconds += 15;
        finishIfReady();
    }

    public void taskFinished(long account, Type type, long target, Story.Mode mode, UUID attempt) {
        prepare(account);
        if (attempt != null && !attempts.add(attempt)) return;
        for (int i = 0; i < tasks.size(); i++) {
            var task = tasks.get(i);
            if (task.type != type || task.targetId != target || task.completedAt != null
                    || (task.storyMode != null && task.storyMode != mode)) continue;
            var at = Instant.now();
            tasks.set(i, new Task(task.id, task.slotNumber, type, target, task.storyMode, at));
            points.add(new Point(points.size() + 1L, planId, 10, "TASK_COMPLETED", "TASK",
                    Long.toString(task.id), at));
            finishIfReady();
            return;
        }
    }

    private void prepare(long account) {
        var today = LocalDate.now(VIETNAM);
        if (owner != account) {
            owner = account;
            points.clear();
            attempts.clear();
            session = null;
            day = null;
        }
        if (today.equals(day)) return;
        day = today;
        planId++;
        difficulty = Difficulty.EASY;
        seconds = 0;
        completed = null;
        tasks.clear();
        addTasks();
    }

    private void addTasks() {
        int size = difficulty.ordinal() + 1;
        for (Type type : Type.values()) {
            int existing = 0;
            for (int i = 0; i < tasks.size(); i++) {
                var task = tasks.get(i);
                if (task.type != type) continue;
                existing++;
                if (type == Type.STORY && task.completedAt == null) {
                    tasks.set(i, new Task(task.id, task.slotNumber, type, task.targetId, storyMode(), null));
                }
            }
            int needed = type == Type.STORY ? (difficulty == Difficulty.HARD ? 2 : 1) : size;
            for (int index = existing; index < needed; index++) {
                int slot = tasks.size() + 1;
                long target = type == Type.QUIZ ? 1 : index + 1L;
                tasks.add(new Task(planId * 10 + slot, slot, type, target,
                        type == Type.STORY ? storyMode() : null, null));
            }
        }
    }

    private Story.Mode storyMode() {
        if (difficulty == Difficulty.EASY) return Story.Mode.EASY;
        return difficulty == Difficulty.HARD ? Story.Mode.HARD : null;
    }

    private void finishIfReady() {
        if (completed != null || seconds < required() || tasks.stream().anyMatch(task -> task.completedAt == null)) return;
        completed = Instant.now();
        int bonus = new int[]{5, 30, 70}[difficulty.ordinal()];
        int prior = points.stream().filter(point -> java.util.Objects.equals(point.planId, planId) && point.reason.equals("PLAN_COMPLETED"))
                .mapToInt(point -> point.delta).sum();
        points.add(new Point(points.size() + 1L, planId, bonus - prior, "PLAN_COMPLETED", "PLAN",
                planId + ":" + difficulty.name(), completed));
    }

    private int required() { return (difficulty.ordinal() + 1) * 600; }

    private DailyPlan snapshot() {
        int earned = points.stream().filter(point -> java.util.Objects.equals(point.planId, planId)).mapToInt(point -> point.delta).sum();
        return new DailyPlan(planId, day, difficulty, seconds, required(), completed == null ? 0 : 1, earned, completed, tasks);
    }

    private <T> Request respond(Callback<T> callback, Supplier<T> data) {
        Runnable result = () -> callback.onSuccess(data.get());
        main.post(result);
        return () -> main.removeCallbacks(result);
    }
}
