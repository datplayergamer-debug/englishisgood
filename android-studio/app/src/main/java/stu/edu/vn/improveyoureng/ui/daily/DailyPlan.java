package stu.edu.vn.improveyoureng.ui.daily;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class DailyPlan {
    public enum Difficulty { EASY, MEDIUM, HARD }
    public enum Type { FLASHCARD, QUIZ, STORY }
    public enum Status { IN_PROGRESS, COMPLETED }

    public static final class Task {
        public final long id, targetId, topicId;
        public final String targetTitle;
        public final int slotNumber;
        public final Type type;
        public final Story.Mode storyMode;
        public final Instant completedAt;

        public Task(long id, int slot, Type type, long target, Story.Mode mode, Instant completedAt) {
            this(id, slot, type, target, type == Type.QUIZ ? 1 : type == Type.STORY && target == 2 ? 3 : target,
                    null, mode, completedAt);
        }

        public Task(long id, int slot, Type type, long target, long topicId, String targetTitle, Story.Mode mode,
                    Instant completedAt) {
            this.topicId = topicId;
            this.targetTitle = targetTitle;
            this.id = id;
            this.slotNumber = slot;
            this.type = type;
            this.targetId = target;
            this.storyMode = mode;
            this.completedAt = completedAt;
        }
    }

    public static final class Point {
        public final long id;
        public final Long planId;
        public final int delta;
        public final String reason, sourceType, sourceId;
        public final Instant createdAt;

        public Point(long id, Long planId, int delta, String reason, String sourceType, String sourceId, Instant at) {
            this.id = id;
            this.planId = planId;
            this.delta = delta;
            this.reason = reason;
            this.sourceType = sourceType;
            this.sourceId = sourceId;
            this.createdAt = at;
        }
    }

    public final long id;
    public final LocalDate date;
    public final Difficulty difficulty;
    public final int activeSeconds, requiredSeconds, streakCount, earnedPoints;
    public final Instant completedAt;
    public final Status status;
    public final List<Task> tasks;
    public final List<Option> options;

    public static final class Option {
        public final int minutes, basePoints;

        public Option(int minutes, int basePoints) {
            this.minutes = minutes;
            this.basePoints = basePoints;
        }
    }

    public DailyPlan(long id, LocalDate date, Difficulty difficulty, int activeSeconds, int requiredSeconds,
                     int streakCount, int earnedPoints, Instant completedAt, List<Task> tasks) {
        this(id, date, difficulty, activeSeconds, requiredSeconds, streakCount, earnedPoints, completedAt, tasks,
                java.util.Arrays.asList(new Option(10, 35), new Option(20, 80), new Option(30, 150)));
    }

    public DailyPlan(long id, LocalDate date, Difficulty difficulty, int activeSeconds, int requiredSeconds,
                     int streakCount, int earnedPoints, Instant completedAt, List<Task> tasks, List<Option> options) {
        this.id = id;
        this.date = date;
        this.difficulty = difficulty;
        this.activeSeconds = activeSeconds;
        this.requiredSeconds = requiredSeconds;
        this.streakCount = streakCount;
        this.earnedPoints = earnedPoints;
        this.completedAt = completedAt;
        this.status = completedAt == null ? Status.IN_PROGRESS : Status.COMPLETED;
        this.tasks = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(tasks));
        this.options = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(options));
    }
}
