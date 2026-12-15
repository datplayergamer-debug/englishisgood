package stu.edu.vn.improveyoureng.data.remote;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Collections;
import java.util.UUID;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.data.model.QuizResult;

public final class QuizJson {
    private QuizJson() {}

    static Quiz.Summary summary(JSONObject value) throws JSONException {
        long count = positive(value, "questionCount");
        if (count > Integer.MAX_VALUE) throw new JSONException("questionCount");
        return new Quiz.Summary(positive(value, "id"), positive(value, "topicId"),
                required(value, "title"), (int) count);
    }

    static Quiz quiz(JSONObject value) throws JSONException {
        return quiz(value, false);
    }

    private static Quiz quiz(JSONObject value, boolean savedDraft) throws JSONException {
        Quiz.Summary summary = summary(value);
        JSONArray items = value.getJSONArray("questions");
        if (items.length() != summary.questionCount) throw new JSONException("questions");
        Set<Long> ids = new HashSet<>();
        List<Quiz.Question> questions = new ArrayList<>(items.length());
        for (int index = 0; index < items.length(); index++) {
            JSONObject question = items.getJSONObject(index);
            long id = positive(question, "id");
            if (!ids.add(id)) throw new JSONException("question id");
            questions.add(question(id, question, savedDraft));
        }
        return new Quiz(summary, questions);
    }

    private static Quiz.Question question(long id, JSONObject value, boolean readDisplayOrder) throws JSONException {
        JSONArray options = value.getJSONArray("options");
        if (options.length() != Quiz.KEYS.length()) throw new JSONException("options");
        List<String> texts = new ArrayList<>(Quiz.KEYS.length());
        for (int key = 0; key < Quiz.KEYS.length(); key++) {
            JSONObject option = options.getJSONObject(key);
            if (!required(option, "key").equals(String.valueOf(Quiz.KEYS.charAt(key)))) {
                throw new JSONException("option key");
            }
            texts.add(required(option, "text"));
        }
        String order = Quiz.KEYS;
        if (readDisplayOrder && !value.isNull("optionOrder")) {
            order = required(value, "optionOrder");
            if (!order.matches("[ABCD]{4}") || order.chars().distinct().count() != Quiz.KEYS.length()) {
                throw new JSONException("optionOrder");
            }
        }
        return new Quiz.Question(id, required(value, "prompt"), texts, order);
    }

    static QuizResult.Summary historyItem(JSONObject value) throws JSONException {
        String id = required(value, "attemptId");
        UUID attemptId;
        Instant submittedAt;
        try {
            attemptId = UUID.fromString(id);
            submittedAt = Instant.parse(required(value, "submittedAt"));
        } catch (IllegalArgumentException | DateTimeParseException error) {
            throw new JSONException("attempt identity");
        }
        long correct = ContentJson.integer(value, "correctCount");
        long total = positive(value, "totalCount");
        Object rawScore = value.get("score");
        double score = rawScore instanceof Number ? ((Number) rawScore).doubleValue() : Double.NaN;
        if (!"QUIZ".equals(required(value, "type")) || !attemptId.toString().equals(id)
                || correct < 0 || correct > total || total > Integer.MAX_VALUE || !(score >= 0 && score <= 10)) {
            throw new JSONException("attempt summary");
        }
        return new QuizResult.Summary(attemptId, positive(value, "quizId"), required(value, "quizTitle"),
                score, (int) correct, (int) total, submittedAt);
    }

    static QuizResult result(ApiClient.Response response, UUID expected) throws ApiClient.Failure {
        if (response.status != 200) throw ApiClient.invalidResponse();
        try {
            JSONObject value = new JSONObject(response.text);
            QuizResult.Summary summary = historyItem(value);
            JSONArray review = value.getJSONArray("review");
            if (!summary.attemptId.equals(expected) || review.length() != summary.totalCount) {
                throw new JSONException("attempt result");
            }
            List<QuizResult.ReviewItem> items = new ArrayList<>(review.length());
            Set<Long> ids = new HashSet<>();
            int correctCount = 0;
            boolean hasDisplayOrder = true;
            for (int index = 0; index < review.length(); index++) {
                JSONObject item = review.getJSONObject(index);
                hasDisplayOrder &= !item.isNull("optionOrder");
                long id = positive(item, "questionId");
                String selected = item.get("selectedKey") == JSONObject.NULL ? null : required(item, "selectedKey");
                String correctKey = required(item, "correctKey");
                Object correct = item.get("isCorrect");
                String explanation = item.get("explanation") == JSONObject.NULL ? null : ContentJson.string(item, "explanation");
                if (!ids.add(id) || (selected != null && !Quiz.isOption(selected)) || !Quiz.isOption(correctKey)
                        || !(correct instanceof Boolean) || (Boolean) correct != correctKey.equals(selected)) {
                    throw new JSONException("review item");
                }
                if ((Boolean) correct) correctCount++;
                items.add(new QuizResult.ReviewItem(question(id, item, true), selected, correctKey, (Boolean) correct, explanation));
            }
            if (correctCount != summary.correctCount) throw new JSONException("review count");
            return new QuizResult(summary, items, hasDisplayOrder);
        } catch (JSONException error) {
            throw ApiClient.invalidResponse();
        }
    }

    public static QuizDraft draft(String json) throws JSONException {
        JSONObject value = new JSONObject(json);
        Quiz quiz = quiz(value.getJSONObject("quiz"), true);
        long position = ContentJson.integer(value, "position");
        if (position < 0 || position >= quiz.questions.size()) throw new JSONException("position");
        UUID attemptId = null;
        if (value.has("attemptId")) {
            String id = required(value, "attemptId");
            try {
                attemptId = UUID.fromString(id);
            } catch (IllegalArgumentException error) {
                throw new JSONException("attemptId");
            }
            if (!attemptId.toString().equals(id)) throw new JSONException("attemptId");
        }
        if (value.optBoolean("submitted", false)) {
            if (attemptId == null || value.has("answers")) throw new JSONException("receipt");
            return new QuizDraft(quiz, (int) position, Collections.nCopies(quiz.questions.size(), null), attemptId, true);
        }
        JSONArray answers = value.getJSONArray("answers");
        if (answers.length() != quiz.questions.size()) throw new JSONException("answers");
        List<String> selections = new ArrayList<>(answers.length());
        for (int index = 0; index < answers.length(); index++) {
            JSONObject answer = answers.getJSONObject(index);
            if (positive(answer, "questionId") != quiz.questions.get(index).id) throw new JSONException("answer id");
            Object key = answer.get("selectedKey");
            if (key == JSONObject.NULL) selections.add(null);
            else if (key instanceof String && Quiz.isOption((String) key)) selections.add((String) key);
            else throw new JSONException("selectedKey");
        }
        return new QuizDraft(quiz, (int) position, selections, attemptId, false);
    }

    public static String encode(QuizDraft draft) throws JSONException {
        JSONArray questions = new JSONArray();
        for (Quiz.Question question : draft.quiz.questions) {
            JSONArray options = new JSONArray();
            for (int key = 0; key < Quiz.KEYS.length(); key++) {
                options.put(new JSONObject().put("key", String.valueOf(Quiz.KEYS.charAt(key)))
                        .put("text", question.options.get(key)));
            }
            questions.put(new JSONObject().put("id", question.id).put("prompt", question.prompt)
                    .put("options", options).put("optionOrder", question.optionOrder));
        }
        Quiz.Summary summary = draft.quiz.summary;
        JSONObject quiz = new JSONObject().put("id", summary.id).put("topicId", summary.topicId)
                .put("title", summary.title).put("questionCount", summary.questionCount).put("questions", questions);
        JSONObject record = new JSONObject().put("quiz", quiz).put("position", draft.position);
        if (draft.attemptId != null) record.put("attemptId", draft.attemptId.toString());
        if (draft.submitted) record.put("submitted", true);
        else record.put("answers", answers(draft, false));
        return record.toString();
    }

    static JSONObject submission(QuizDraft draft) throws JSONException {
        return new JSONObject().put("attemptId", draft.attemptId.toString())
                .put("quizId", draft.quiz.summary.id).put("answers", answers(draft, true));
    }

    private static JSONArray answers(QuizDraft draft, boolean includeDisplayOrder) throws JSONException {
        JSONArray answers = new JSONArray();
        for (int index = 0; index < draft.quiz.questions.size(); index++) {
            String selection = draft.selections.get(index);
            Quiz.Question question = draft.quiz.questions.get(index);
            JSONObject answer = new JSONObject().put("questionId", question.id)
                    .put("selectedKey", selection == null ? JSONObject.NULL : selection);
            if (includeDisplayOrder) answer.put("optionOrder", question.optionOrder);
            answers.put(answer);
        }
        return answers;
    }

    static void verifyResult(ApiClient.Response response, QuizDraft draft) throws ApiClient.Failure {
        QuizResult.Summary summary = result(response, draft.attemptId).summary;
        if (summary.quizId != draft.quiz.summary.id || summary.totalCount != draft.quiz.questions.size()) {
            throw ApiClient.invalidResponse();
        }
    }

    private static long positive(JSONObject value, String key) throws JSONException {
        long number = ContentJson.integer(value, key);
        if (number <= 0) throw new JSONException(key);
        return number;
    }

    private static String required(JSONObject value, String key) throws JSONException {
        String text = ContentJson.string(value, key);
        if (text.trim().isEmpty()) throw new JSONException(key);
        return text;
    }
}
