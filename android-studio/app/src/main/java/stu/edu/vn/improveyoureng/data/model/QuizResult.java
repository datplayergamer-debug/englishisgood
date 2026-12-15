package stu.edu.vn.improveyoureng.data.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public final class QuizResult {
    public final Summary summary;
    public final List<ReviewItem> review;
    public final boolean hasDisplayOrder;

    public QuizResult(Summary summary, List<ReviewItem> review) {
        this(summary, review, true);
    }

    public QuizResult(Summary summary, List<ReviewItem> review, boolean hasDisplayOrder) {
        this.summary = summary;
        this.review = Collections.unmodifiableList(new ArrayList<>(review));
        this.hasDisplayOrder = hasDisplayOrder;
    }

    public QuizResult withSavedOrder(Quiz quiz) {
        if (hasDisplayOrder || quiz == null || quiz.summary.id != summary.quizId
                || quiz.questions.size() != review.size()) return this;
        var items = new HashMap<Long, ReviewItem>();
        for (ReviewItem item : review) items.put(item.question.id, item);
        List<ReviewItem> ordered = new ArrayList<>(review.size());
        for (Quiz.Question saved : quiz.questions) {
            ReviewItem item = items.remove(saved.id);
            if (item == null) return this;
            Quiz.Question question = new Quiz.Question(saved.id, item.question.prompt, item.question.options, saved.optionOrder);
            ordered.add(new ReviewItem(question, item.selectedKey, item.correctKey, item.correct, item.explanation));
        }
        return new QuizResult(summary, ordered);
    }

    public static final class Summary {
        public final UUID attemptId;
        public final long quizId;
        public final String title;
        public final double score;
        public final int correctCount;
        public final int totalCount;
        public final Instant submittedAt;

        public Summary(UUID attemptId, long quizId, String title, double score,
                       int correctCount, int totalCount, Instant submittedAt) {
            this.attemptId = attemptId;
            this.quizId = quizId;
            this.title = title;
            this.score = score;
            this.correctCount = correctCount;
            this.totalCount = totalCount;
            this.submittedAt = submittedAt;
        }
    }

    public static final class ReviewItem {
        public final Quiz.Question question;
        public final String selectedKey;
        public final String correctKey;
        public final boolean correct;
        public final String explanation;

        public ReviewItem(Quiz.Question question, String selectedKey, String correctKey, boolean correct, String explanation) {
            this.question = question;
            this.selectedKey = selectedKey;
            this.correctKey = correctKey;
            this.correct = correct;
            this.explanation = explanation;
        }
    }
}
