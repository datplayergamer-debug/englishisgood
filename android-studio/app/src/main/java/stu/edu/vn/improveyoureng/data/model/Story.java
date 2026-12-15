package stu.edu.vn.improveyoureng.data.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Story {
    public enum Mode { EASY, HARD }

    public static final class Summary {
        public final long id;
        public final String title;
        public final int keywordCount;

        public Summary(long id, String title, int keywordCount) {
            this.id = id;
            this.title = title;
            this.keywordCount = keywordCount;
        }
    }

    public static final class Keyword {
        public final long vocabularyId;
        public final int start;
        public final int end;

        public Keyword(long vocabularyId, int start, int end) {
            this.vocabularyId = vocabularyId;
            this.start = start;
            this.end = end;
        }
    }

    public static final class Reading {
        public final Summary summary;
        public final String content;
        public final String translationVi;
        public final List<Keyword> keywords;

        public Reading(Summary summary, String content, String translationVi, List<Keyword> keywords) {
            this.summary = summary;
            this.content = content;
            this.translationVi = translationVi;
            this.keywords = Collections.unmodifiableList(new ArrayList<>(keywords));
        }
    }

    public static final class Blank {
        public final long id;
        public final int position;

        public Blank(long id, int position) {
            this.id = id;
            this.position = position;
        }
    }

    public static final class Exercise {
        public final String template;
        public final List<Blank> blanks;
        public final List<String> wordBank;

        public Exercise(String template, List<Blank> blanks, List<String> wordBank) {
            this.template = template;
            this.blanks = Collections.unmodifiableList(new ArrayList<>(blanks));
            this.wordBank = Collections.unmodifiableList(new ArrayList<>(wordBank));
        }
    }

    public static final class HistoryItem {
        public final java.util.UUID attemptId;
        public final long topicId;
        public final long storyId;
        public final String title;
        public final Mode mode;
        public final BigDecimal score;
        public final java.time.Instant submittedAt;

        public HistoryItem(java.util.UUID attemptId, long topicId, long storyId, String title,
                           Mode mode, BigDecimal score, java.time.Instant submittedAt) {
            this.attemptId = attemptId;
            this.topicId = topicId;
            this.storyId = storyId;
            this.title = title;
            this.mode = mode;
            this.score = score;
            this.submittedAt = submittedAt;
        }
    }

    public static final class Result implements Serializable {
        private static final long serialVersionUID = 1L;
        public final BigDecimal score;
        public final List<Review> review;

        public Result(BigDecimal score, List<Review> review) {
            this.score = score;
            this.review = Collections.unmodifiableList(new ArrayList<>(review));
        }
    }

    public static final class Review implements Serializable {
        private static final long serialVersionUID = 1L;
        public final long vocabularyId;
        public final String submitted;
        public final String correct;
        public final boolean isCorrect;

        public Review(String submitted, String correct, boolean isCorrect) {
            this(0, submitted, correct, isCorrect);
        }

        public Review(long vocabularyId, String submitted, String correct, boolean isCorrect) {
            this.vocabularyId = vocabularyId;
            this.submitted = submitted;
            this.correct = correct;
            this.isCorrect = isCorrect;
        }
    }

    private Story() {}
}
