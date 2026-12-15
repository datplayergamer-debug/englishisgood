package stu.edu.vn.improveyoureng;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import static org.junit.Assert.*;

public class QuizDraftTest {
    @Test public void newAndRetakenAttemptsKeepAllQuestionsAndMixTheirOrder() {
        var options = List.of("One", "Two", "Three", "Four");
        var quiz = new Quiz(new Quiz.Summary(7, 1, "Quiz", 4), List.of(
                new Quiz.Question(10, "First?", options),
                new Quiz.Question(20, "Second?", options),
                new Quiz.Question(30, "Third?", options),
                new Quiz.Question(40, "Fourth?", options)));
        Set<List<Long>> questionOrders = new HashSet<>();
        Set<String> optionOrders = new HashSet<>();
        QuizDraft attempt = QuizDraft.start(quiz);
        for (int run = 0; run < 12; run++) {
            assertEquals(0, attempt.answeredCount());
            List<Long> questionIds = attempt.quiz.questions.stream().map(q -> q.id).collect(Collectors.toList());
            assertEquals(Set.of(10L, 20L, 30L, 40L), new HashSet<>(questionIds));
            questionOrders.add(questionIds);
            for (Quiz.Question question : attempt.quiz.questions) {
                assertEquals(4, question.optionOrder.length());
                assertTrue(Quiz.KEYS.chars().allMatch(key -> question.optionOrder.indexOf(key) >= 0));
                assertEquals(options, question.options);
                optionOrders.add(question.optionOrder);
            }
            attempt = QuizDraft.start(attempt.select("A").forSubmission().receipt().quiz);
        }
        assertTrue(questionOrders.size() > 1);
        assertTrue(optionOrders.size() > 1);
    }

    @Test public void navigationPreservesSelectionsAndUnansweredQuestions() {
        var options = Arrays.asList("One", "Two", "Three", "Four");
        var quiz = new Quiz(new Quiz.Summary(7, 1, "Quiz", 2), Arrays.asList(
                new Quiz.Question(10, "First?", options),
                new Quiz.Question(20, "Second?", options)));

        QuizDraft initial = QuizDraft.start(quiz);
        assertSame(initial, initial.move(-1));
        assertSame(initial, initial.select("a"));
        assertSame(initial, initial.select(""));
        QuizDraft second = initial.select("A").move(1);
        assertNull(initial.selections.get(0));
        assertNull(second.selections.get(second.position));
        assertEquals(1, second.answeredCount());
        assertSame(second, second.move(1));
        QuizDraft first = second.select("D").move(-1);
        assertEquals(Arrays.asList("A", "D"), first.selections);
        assertEquals(2, first.answeredCount());
    }
}
