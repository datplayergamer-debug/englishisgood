package stu.edu.vn.improveyoureng.data.remote;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.AttemptDetail;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary.Type;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.QuizResult;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.repository.AttemptHistoryRepository;
import stu.edu.vn.improveyoureng.data.repository.QuizRepository;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import static stu.edu.vn.improveyoureng.data.remote.ContentJson.integer;
import static stu.edu.vn.improveyoureng.data.remote.ContentJson.string;

public final class RemoteAttemptHistoryRepository implements AttemptHistoryRepository {
    private final RemoteAuthRepository auth;
    private final QuizRepository quizzes;

    public RemoteAttemptHistoryRepository(RemoteAuthRepository auth, QuizRepository quizzes) {
        this.auth = auth;
        this.quizzes = quizzes;
    }

    @Override public Request history(Callback<List<AttemptSummary>> callback) {
        return auth.contentValue(call -> {
            var ids = new HashSet<String>();
            return ContentJson.list(call.send("GET", "/me/attempts?type=ALL"), row -> {
                AttemptSummary item = summary(row, "title");
                if (!ids.add(item.type + ":" + item.id)) throw new JSONException("Duplicate attempt");
                return item;
            });
        }, callback);
    }

    @Override public Request detail(Type type, UUID id, Callback<AttemptDetail> callback) {
        if (type == Type.QUIZ) {
            return quizzes.attempt(id, new Callback<QuizResult>() {
                @Override public void onSuccess(QuizResult result) {
                    var row = result.summary;
                    callback.onSuccess(new AttemptDetail(new AttemptSummary(type, id, row.title, null,
                            BigDecimal.valueOf(row.score), row.correctCount, row.totalCount, row.submittedAt), result));
                }

                @Override public void onError(ApiError error) { callback.onError(error); }
            });
        }
        return auth.contentValue(call -> {
            var response = call.send("GET", "/me/attempts/" + id + "?type=" + type);
            return RemoteStoryRepository.parse(response, row -> {
                JSONObject value = row.getJSONObject("summary");
                var saved = RemoteStoryRepository.historyItem(value);
                if (!id.equals(saved.attemptId)) throw new JSONException("Story attempt identity");
                return new AttemptDetail(summary(value, "storyTitle"),
                        RemoteStoryRepository.result(value, row.getJSONArray("review"), null));
            });
        }, callback);
    }

    private static AttemptSummary summary(JSONObject row, String titleKey) throws JSONException {
        try {
            Type type = Type.valueOf(string(row, "type"));
            String rawId = string(row, "attemptId");
            UUID id = UUID.fromString(rawId);
            String title = string(row, titleKey);
            Object rawScore = row.get("score");
            long correct = integer(row, "correctCount");
            long total = integer(row, "totalCount");
            if (!id.toString().equals(rawId) || title.trim().isEmpty() || !(rawScore instanceof Number)
                    || total < 1 || total > Integer.MAX_VALUE || correct < 0 || correct > total) {
                throw new JSONException("Invalid attempt summary");
            }
            BigDecimal score = new BigDecimal(rawScore.toString());
            if (score.signum() < 0 || score.compareTo(BigDecimal.TEN) > 0) throw new JSONException("Invalid score");
            Story.Mode mode = type == Type.STORY ? Story.Mode.valueOf(string(row, "mode")) : null;
            return new AttemptSummary(type, id, title, mode, score, (int) correct, (int) total,
                    Instant.parse(string(row, "submittedAt")));
        } catch (IllegalArgumentException | DateTimeException ex) {
            throw new JSONException("Invalid attempt summary");
        }
    }
}
