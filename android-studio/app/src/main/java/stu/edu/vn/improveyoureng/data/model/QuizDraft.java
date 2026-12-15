package stu.edu.vn.improveyoureng.data.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class QuizDraft {
    public final Quiz quiz;
    public final int position;
    public final List<String> selections;

    public final UUID attemptId;
    public final boolean submitted;

    public QuizDraft(Quiz quiz, int position, List<String> selections) {
        this(quiz, position, selections, null, false);
    }

    public QuizDraft(Quiz quiz, int position, List<String> selections, UUID attemptId, boolean submitted) {
        this.quiz = quiz;
        this.attemptId = attemptId;
        this.submitted = submitted;
        this.position = position;
        this.selections = Collections.unmodifiableList(new ArrayList<>(selections));
    }

    public static QuizDraft start(Quiz quiz) {
        List<Quiz.Question> questions = new ArrayList<>(quiz.questions.size());
        List<Character> keys = new ArrayList<>(List.of('A', 'B', 'C', 'D'));
        for (Quiz.Question question : quiz.questions) {
            Collections.shuffle(keys);
            StringBuilder order = new StringBuilder();
            for (char key : keys) order.append(key);
            questions.add(new Quiz.Question(question.id, question.prompt, question.options, order.toString()));
        }
        Collections.shuffle(questions);
        return new QuizDraft(new Quiz(quiz.summary, questions), 0, Collections.nCopies(questions.size(), null));
    }

    public QuizDraft select(String key) {
        if (attemptId != null || !Quiz.isOption(key) || key.equals(selections.get(position))) return this;
        List<String> next = new ArrayList<>(selections);
        next.set(position, key);
        return new QuizDraft(quiz, position, next);
    }

    public QuizDraft move(int step) {
        int next = position + step;
        return attemptId != null || next < 0 || next >= quiz.questions.size() || next == position
                ? this : new QuizDraft(quiz, next, selections);
    }

    public QuizDraft forSubmission() {
        return attemptId == null ? new QuizDraft(quiz, position, selections, UUID.randomUUID(), false) : this;
    }

    public QuizDraft receipt() {
        return new QuizDraft(quiz, position, Collections.nCopies(quiz.questions.size(), null), attemptId, true);
    }

    public int answeredCount() {
        int count = 0;
        for (String selection : selections) {
            if (selection != null) count++;
        }
        return count;
    }
}
