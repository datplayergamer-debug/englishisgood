package stu.edu.vn.improveyoureng.data.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class AttemptSummary {
    public enum Type { QUIZ, STORY }

    public final Type type;
    public final UUID id;
    public final String title;
    public final Story.Mode mode;
    public final BigDecimal score;
    public final int correct, total;
    public final Instant submittedAt;

    public AttemptSummary(Type type, UUID id, String title, Story.Mode mode, BigDecimal score,
                          int correct, int total, Instant submittedAt) {
        this.type = type;
        this.id = id;
        this.title = title;
        this.mode = mode;
        this.score = score;
        this.correct = correct;
        this.total = total;
        this.submittedAt = submittedAt;
    }
}
