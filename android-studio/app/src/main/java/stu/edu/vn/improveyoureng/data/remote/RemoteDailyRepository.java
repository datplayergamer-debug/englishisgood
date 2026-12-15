package stu.edu.vn.improveyoureng.data.remote;

import android.net.ConnectivityManager;
import android.os.SystemClock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlan;
import stu.edu.vn.improveyoureng.ui.daily.DailyRepository;

public final class RemoteDailyRepository implements DailyRepository {
    private final RemoteAuthRepository auth;
    private final ConnectivityManager connectivity;
    private UUID study;
    private boolean studyOpened;
    private Request signal;
    private volatile long signalGeneration;

    public RemoteDailyRepository(RemoteAuthRepository auth, ConnectivityManager connectivity) {
        this.auth = auth;
        this.connectivity = connectivity;
    }

    @Override public Request today(long owner, Callback<DailyPlan> callback) {
        return send(owner, "POST", "/me/daily-plans/today", null, RemoteDailyRepository::plan, callback);
    }

    @Override public Request upgrade(long owner, long planId, DailyPlan.Difficulty level, Callback<DailyPlan> callback) {
        return send(owner, "PUT", "/me/daily-plans/" + planId + "/difficulty", body("difficulty", level.name()), response -> {
            var updated = plan(response);
            if (updated.id != planId || updated.difficulty.ordinal() < level.ordinal()) throw ApiClient.invalidResponse();
            return updated;
        }, callback);
    }

    @Override public Request points(long owner, Callback<List<DailyPlan.Point>> callback) {
        return points(owner, 0, callback);
    }

    @Override public Request points(long owner, long before, Callback<List<DailyPlan.Point>> callback) {
        String path = "/me/point-transactions?limit=50" + (before > 0 ? "&beforeId=" + before : "");
        return send(owner, "GET", path, null, response -> ContentJson.list(response, row ->
                new DailyPlan.Point(positive(row, "id"), row.isNull("planId") ? null : positive(row, "planId"), Math.toIntExact(ContentJson.integer(row, "delta")),
                        row.getString("reason"), row.getString("sourceType"), row.getString("sourceId"),
                        Instant.parse(row.getString("createdAt")))), callback);
    }

    @Override public Request earnedXp(long owner, Callback<Long> callback) {
        return send(owner, "GET", "/me/earned-xp", null, response ->
                nonnegative(new JSONObject(response.text), "earnedXp"), callback);
    }

    @Override public void start(long owner, UUID id) {
        pause();
        study = id;
        studyOpened = false;
        openStudy(owner, id);
    }

    @Override public void heartbeat(long owner, UUID id, long sequence) {
        if (!id.equals(study) || signal != null) return;
        if (!studyOpened) {
            openStudy(owner, id);
            return;
        }
        long queued = SystemClock.elapsedRealtime();
        long generation = signalGeneration;
        String path = "/me/study-sessions/" + id + "/heartbeats/" + sequence;
        signal = auth.accountContent(owner, "PUT", path, null,
                () -> generation == signalGeneration && DeviceNetwork.isConnected(connectivity) && SystemClock.elapsedRealtime() - queued < 2_000,
                response -> {
                    if (response.status != 204) throw ApiClient.invalidResponse();
                    return null;
                }, new Callback<Void>() {
                    @Override public void onSuccess(Void unused) { signal = null; }
                    @Override public void onError(ApiError error) {
                        signal = null;
                    }
                });
    }

    @Override public void pause() {
        signalGeneration++;
        if (signal != null) signal.cancel();
        signal = null;
    }

    private void openStudy(long owner, UUID id) {
        long queued = SystemClock.elapsedRealtime();
        long generation = signalGeneration;
        signal = auth.accountContent(owner, "POST", "/me/study-sessions", body("sessionId", id.toString()),
                () -> generation == signalGeneration && DeviceNetwork.isConnected(connectivity) && SystemClock.elapsedRealtime() - queued < 2_000,
                response -> {
                    verifyId(new JSONObject(response.text), "sessionId", id);
                    return null;
                }, new Callback<Void>() {
                    @Override public void onSuccess(Void unused) { studyOpened = true; signal = null; }
                    @Override public void onError(ApiError error) { signal = null; }
                });
    }

    @Override public Request startFlashcards(long owner, UUID id, long topic, Callback<List<Long>> callback) {
        return send(owner, "POST", "/me/flashcard-sessions", body("sessionId", id.toString(), "topicId", topic),
                response -> {
                    var row = new JSONObject(response.text);
                    verifyId(row, "sessionId", id);
                    if (positive(row, "topicId") != topic) throw ApiClient.invalidResponse();
                    var ids = row.getJSONArray("vocabularyIds");
                    var result = new ArrayList<Long>();
                    for (int index = 0; index < ids.length(); index++) {
                        Object value = ids.get(index);
                        if (!(value instanceof Integer || value instanceof Long)) throw ApiClient.invalidResponse();
                        long card = ((Number) value).longValue();
                        if (card <= 0 || result.contains(card)) throw ApiClient.invalidResponse();
                        result.add(card);
                    }
                    if (result.isEmpty()) throw ApiClient.invalidResponse();
                    return result;
                }, callback);
    }

    @Override public Request finishFlashcards(long owner, UUID id, List<Long> cards, Callback<Void> callback) {
        return send(owner, "PUT", "/me/flashcard-sessions/" + id + "/completion",
                body("reviewedVocabularyIds", new JSONArray(cards)), response -> {
                    verifyId(new JSONObject(response.text), "eventId", id);
                    return null;
                }, callback);
    }

    private <T> Request send(long owner, String method, String path, JSONObject body,
                             RemoteAuthRepository.ContentResponse<T> parse, Callback<T> callback) {
        return auth.accountContent(owner, method, path, body, () -> true, response -> {
            if (response.status != 200) throw ApiClient.invalidResponse();
            try {
                return parse.read(response);
            } catch (JSONException | IllegalArgumentException | ArithmeticException | java.time.DateTimeException error) {
                throw ApiClient.invalidResponse();
            }
        }, callback);
    }

    private static DailyPlan plan(ApiClient.Response response) throws Exception {
        var row = new JSONObject(response.text);
        var items = row.getJSONArray("tasks");
        var tasks = new ArrayList<DailyPlan.Task>();
        for (int i = 0; i < items.length(); i++) {
            var task = items.getJSONObject(i);
            var type = DailyPlan.Type.valueOf(task.getString("type"));
            var mode = task.isNull("storyMode") ? null : Story.Mode.valueOf(task.getString("storyMode"));
            tasks.add(new DailyPlan.Task(positive(task, "id"), Math.toIntExact(positive(task, "slotNumber")),
                    type, positive(task, "targetId"), positive(task, "topicId"), task.getString("targetTitle"),
                    mode, optionalInstant(task)));
        }
        long id = positive(row, "id");
        var date = LocalDate.parse(row.getString("date"));
        var difficulty = DailyPlan.Difficulty.valueOf(row.getString("difficulty"));
        int active = Math.toIntExact(nonnegative(row, "activeSeconds"));
        int required = Math.toIntExact(positive(row, "requiredSeconds"));
        int streak = Math.toIntExact(nonnegative(row, "streakCount"));
        int earned = Math.toIntExact(nonnegative(row, "earnedPoints"));
        var completed = optionalInstant(row);
        var configured = row.optJSONArray("options");
        if (configured == null) {
            return checkedStatus(row, new DailyPlan(id, date, difficulty, active, required, streak, earned, completed, tasks));
        }
        var options = new ArrayList<DailyPlan.Option>();
        if (configured.length() != DailyPlan.Difficulty.values().length) throw ApiClient.invalidResponse();
        for (int i = 0; i < configured.length(); i++) {
            var option = configured.getJSONObject(i);
            options.add(new DailyPlan.Option(Math.toIntExact(positive(option, "minutes")),
                    Math.toIntExact(positive(option, "basePoints"))));
        }
        return checkedStatus(row, new DailyPlan(id, date, difficulty, active, required, streak, earned, completed, tasks, options));
    }

    private static DailyPlan checkedStatus(JSONObject row, DailyPlan result) throws Exception {
        if (!result.status.name().equals(row.getString("status"))) throw ApiClient.invalidResponse();
        return result;
    }

    private static Instant optionalInstant(JSONObject row) throws JSONException {
        return row.isNull("completedAt") ? null : Instant.parse(row.getString("completedAt"));
    }

    private static long positive(JSONObject row, String key) throws JSONException {
        long value = ContentJson.integer(row, key);
        if (value <= 0) throw new JSONException("Expected positive " + key);
        return value;
    }

    private static long nonnegative(JSONObject row, String key) throws JSONException {
        long value = ContentJson.integer(row, key);
        if (value < 0) throw new JSONException("Expected nonnegative " + key);
        return value;
    }

    private static void verifyId(JSONObject row, String key, UUID id) throws Exception {
        if (!id.toString().equals(row.getString(key))) throw ApiClient.invalidResponse();
    }

    private static JSONObject body(Object... fields) {
        var result = new JSONObject();
        try {
            for (int index = 0; index < fields.length; index += 2) result.put((String) fields[index], fields[index + 1]);
            return result;
        } catch (JSONException error) {
            throw new IllegalArgumentException(error);
        }
    }
}
