package stu.edu.vn.improveyoureng.data.model;

import java.time.Instant;

public final class LearningBadge {
    public enum Code { STREAK_7, STREAK_30, DAYS_100, HARD_PLAN }

    public final Code code;
    public final Instant earnedAt;

    public LearningBadge(Code code, Instant earnedAt) {
        this.code = code;
        this.earnedAt = earnedAt;
    }
}
