package stu.edu.vn.improveyoureng.data.remote;

import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.ui.quiz.QuizReviewAdapter;
import static org.junit.Assert.*;

public final class QuizShuffleTest {
    @Test public void draftKeepsDisplayOrderAndSubmitsOriginalKeys() throws Exception {
        var quiz = new Quiz(new Quiz.Summary(3, 1, "Quiz", 2), List.of(
                new Quiz.Question(20, "Second", List.of("A2", "B2", "C2", "D2"), "BDAC"),
                new Quiz.Question(10, "First", List.of("A1", "B1", "C1", "D1"), "DCBA")));
        QuizDraft resumed = QuizJson.draft(QuizJson.encode(
                new QuizDraft(quiz, 1, List.of("B", "D"))));

        assertEquals(1, resumed.position);
        assertEquals(20, resumed.quiz.questions.get(0).id);
        assertEquals(10, resumed.quiz.questions.get(1).id);
        assertEquals("BDAC", resumed.quiz.questions.get(0).optionOrder);
        assertEquals("DCBA", resumed.quiz.questions.get(1).optionOrder);
        assertEquals("B2", resumed.quiz.questions.get(0).optionTextAt(0));
        assertEquals("D1", resumed.quiz.questions.get(1).optionTextAt(0));

        var answers = QuizJson.submission(resumed.forSubmission()).getJSONArray("answers");
        assertEquals(20, answers.getJSONObject(0).getLong("questionId"));
        assertEquals("B", answers.getJSONObject(0).getString("selectedKey"));
        assertEquals("BDAC", answers.getJSONObject(0).getString("optionOrder"));
        assertEquals(10, answers.getJSONObject(1).getLong("questionId"));
        assertEquals("D", answers.getJSONObject(1).getString("selectedKey"));
        assertEquals("DCBA", answers.getJSONObject(1).getString("optionOrder"));
    }

    @Test public void savedDraftWithoutOptionOrderStillOpensInOriginalOrder() throws Exception {
        var quiz = new Quiz(new Quiz.Summary(3, 1, "Quiz", 1), List.of(
                new Quiz.Question(10, "First", List.of("One", "Two", "Three", "Four"))));
        JSONObject saved = new JSONObject(QuizJson.encode(new QuizDraft(quiz, 0, List.of("C"))));
        saved.getJSONObject("quiz").getJSONArray("questions").getJSONObject(0).remove("optionOrder");

        QuizDraft resumed = QuizJson.draft(saved.toString());
        assertEquals(Quiz.KEYS, resumed.quiz.questions.get(0).optionOrder);
        assertEquals("Three", resumed.quiz.questions.get(0).optionTextAt(2));
        assertEquals("C", resumed.selections.get(0));
    }

    @Test public void reviewUsesAttemptOrderAndDisplayedLetters() throws Exception {
        var quiz = new Quiz(new Quiz.Summary(3, 1, "Quiz", 2), List.of(
                new Quiz.Question(20, "Second", List.of("One", "Two", "Three", "Four"), "BDAC"),
                new Quiz.Question(10, "First", List.of("Five", "Six", "Seven", "Eight"))));
        var draft = new QuizDraft(quiz, 0, List.of("B", "A")).forSubmission();
        JSONArray questions = new JSONObject(QuizJson.encode(draft)).getJSONObject("quiz").getJSONArray("questions");
        JSONArray rows = new JSONArray();
        rows.put(questions.getJSONObject(0).put("questionId", 20).put("selectedKey", "B")
                .put("correctKey", "D").put("isCorrect", false).put("explanation", JSONObject.NULL));
        rows.put(questions.getJSONObject(1).put("questionId", 10).put("selectedKey", "A")
                .put("correctKey", "A").put("isCorrect", true).put("explanation", JSONObject.NULL));
        UUID id = draft.attemptId;
        JSONObject response = new JSONObject().put("attemptId", id.toString()).put("quizId", 3)
                .put("type", "QUIZ").put("quizTitle", "Quiz").put("score", 5)
                .put("correctCount", 1).put("totalCount", 2)
                .put("submittedAt", "2026-12-09T00:00:00Z").put("review", rows);
        var result = QuizJson.result(new ApiClient.Response(200, response.toString()), id);
        assertTrue(result.hasDisplayOrder);
        assertEquals(20, result.review.get(0).question.id);
        assertEquals(10, result.review.get(1).question.id);
        assertEquals(Quiz.KEYS, result.review.get(1).question.optionOrder);
        var originalOrder = new JSONArray();
        for (int i : List.of(1, 0)) {
            JSONObject item = rows.getJSONObject(i);
            item.remove("optionOrder");
            originalOrder.put(item);
        }
        response.put("review", originalOrder);
        var legacy = QuizJson.result(new ApiClient.Response(200, response.toString()), id);
        assertFalse(legacy.hasDisplayOrder);
        assertEquals(10, legacy.review.get(0).question.id);
        assertEquals(Quiz.KEYS, legacy.review.get(1).question.optionOrder);
        var restored = legacy.withSavedOrder(quiz);
        assertEquals(20, restored.review.get(0).question.id);
        assertEquals("BDAC", restored.review.get(0).question.optionOrder);
        assertEquals("B", restored.review.get(0).selectedKey);
        assertEquals("D", restored.review.get(0).correctKey);

        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(() -> {
            var context = new ContextThemeWrapper(instrumentation.getTargetContext(), R.style.Theme_Improveyoureng);
            var adapter = new QuizReviewAdapter();
            adapter.replaceRows(result.review);
            var list = new RecyclerView(context);
            list.setLayoutManager(new LinearLayoutManager(context));
            list.setAdapter(adapter);
            list.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
            list.layout(0, 0, 1080, 2400);
            var row = list.findViewHolderForAdapterPosition(0);
            assertNotNull(row);
            assertEquals("Second", text(row.itemView, R.id.quiz_review_prompt));
            assertEquals("A. Two\nB. Four\nC. One\nD. Three", text(row.itemView, R.id.quiz_review_options));
            assertEquals(context.getString(R.string.quiz_review_selected, "A. Two"),
                    text(row.itemView, R.id.quiz_review_selected));
            assertEquals(context.getString(R.string.quiz_review_answer, "B. Four"),
                    text(row.itemView, R.id.quiz_review_answer));
            var next = list.findViewHolderForAdapterPosition(1);
            assertNotNull(next);
            assertEquals("First", text(next.itemView, R.id.quiz_review_prompt));
        });
    }

    private static String text(android.view.View root, int id) {
        return ((TextView) root.findViewById(id)).getText().toString();
    }
}
