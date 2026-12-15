package stu.edu.vn.improveyoureng.data.remote;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.local.QuizDraftStore;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.data.model.QuizResult;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.QuizRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemoteQuizRepository implements QuizRepository {
    private final RemoteAuthRepository auth;
    private final QuizDraftStore drafts;

    private final ConnectivityManager connectivity;

    public RemoteQuizRepository(RemoteAuthRepository auth, ConnectivityManager connectivity, QuizDraftStore drafts) {
        this.auth = auth;
        this.connectivity = connectivity;
        this.drafts = drafts;
    }

    @Override public Request list(long topicId, TopicRepository.Callback<Quiz.Summary> callback) {
        return auth.content(call -> {
            var ids = new HashSet<Long>();
            return ContentJson.list(call.send("GET", "/topics/" + topicId + "/quizzes"), value -> {
                Quiz.Summary quiz = QuizJson.summary(value);
                if (quiz.topicId != topicId || !ids.add(quiz.id)) throw new JSONException("quiz identity");
                return quiz;
            });
        }, callback);
    }

    @Override public Request submit(long owner, QuizDraft draft, Callback<Void> callback) {
        try {
            return auth.postContent(owner, "/quiz-attempts", QuizJson.submission(draft), () -> DeviceNetwork.isConnected(connectivity), response -> {
                QuizJson.verifyResult(response, draft);
                return null;
            }, callback);
        } catch (JSONException error) {
            Handler main = new Handler(Looper.getMainLooper());
            Runnable failure = () -> callback.onError(new ApiError("QUIZ_PAYLOAD_ERROR", "Không tạo được yêu cầu nộp bài."));
            main.post(failure);
            return () -> main.removeCallbacks(failure);
        }
    }

    @Override public Request history(Callback<List<QuizResult.Summary>> callback) {
        return auth.contentValue(call -> ContentJson.list(call.send("GET", "/me/attempts?type=QUIZ"), QuizJson::historyItem), callback);
    }

    @Override public Request attempt(UUID attemptId, Callback<QuizResult> callback) {
        long owner = auth.currentUserId();
        var lookup = new AtomicReference<Request>();
        Request remote = auth.contentValue(call -> QuizJson.result(
                call.send("GET", "/me/attempts/" + attemptId + "?type=QUIZ"), attemptId), new Callback<QuizResult>() {
            @Override public void onSuccess(QuizResult result) {
                if (result.hasDisplayOrder) {
                    callback.onSuccess(result);
                    return;
                }
                lookup.set(drafts.loadAttemptLayout(owner, result.summary.quizId, attemptId, new Callback<Quiz>() {
                    @Override public void onSuccess(Quiz quiz) { callback.onSuccess(result.withSavedOrder(quiz)); }
                    @Override public void onError(ApiError error) { callback.onSuccess(result); }
                }));
            }

            @Override public void onError(ApiError error) { callback.onError(error); }
        });
        return () -> {
            remote.cancel();
            Request local = lookup.get();
            if (local != null) local.cancel();
        };
    }

    @Override public Request detail(long topicId, long quizId, Callback<Quiz> callback) {
        return auth.contentValue(call -> {
            ApiClient.Response response = call.send("GET", "/quizzes/" + quizId);
            if (response.status != 200) throw ApiClient.invalidResponse();
            try {
                Quiz quiz = QuizJson.quiz(new JSONObject(response.text));
                if (quiz.summary.id != quizId || quiz.summary.topicId != topicId) throw new JSONException("quiz identity");
                return quiz;
            } catch (JSONException ex) {
                throw ApiClient.invalidResponse();
            }
        }, callback);
    }
}
