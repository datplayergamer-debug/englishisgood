package stu.edu.vn.improveyoureng.ui.story;

import androidx.lifecycle.ViewModel;
import androidx.lifecycle.MutableLiveData;
import android.os.Handler;
import android.os.Looper;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.local.StoryDraftStore;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.StoryRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryExerciseViewModel extends ViewModel {
    private static final Pattern MARKER = Pattern.compile("\\{\\{([1-9][0-9]*)\\}\\}");
    private final Map<Long, String> answers = new HashMap<>();
    int index;

    public StoryExerciseViewModel() {}

    private static final java.util.concurrent.ExecutorService DISK = Executors.newSingleThreadExecutor();
    final MutableLiveData<Boolean> loaded = new MutableLiveData<>(false);
    final MutableLiveData<Story.Result> result = new MutableLiveData<>();
    final MutableLiveData<Boolean> status = new MutableLiveData<>(false);
    private StoryDraftStore store;
    private StoryRepository repository;
    private BooleanSupplier owns;
    private Handler main;
    private Request request;
    private JSONObject pending;
    Story.Result receipt;
    private boolean closed;
    boolean busy;
    boolean loadFailed;
    String error;
    private long owner, storyId;
    private Story.Mode mode;

    void start(StoryDraftStore store, StoryRepository repository, BooleanSupplier owns,
               long owner, long storyId, Story.Mode mode) {
        if (this.store != null) return;
        this.store = store;
        this.repository = repository;
        this.owns = owns;
        this.owner = owner;
        this.storyId = storyId;
        this.mode = mode;
        main = new Handler(Looper.getMainLooper());
        load();
    }

    void load() {
        loadFailed = false;
        error = null;
        status.setValue(false);
        DISK.execute(() -> {
            try {
                JSONObject saved = store.read();
                // Completed attempts remain in server history. Only unfinished work resumes here.
                JSONObject draft = saved.has("receipt") ? new JSONObject() : saved;
                JSONObject values = draft.optJSONObject("answers");
                Map<Long, String> restored = new HashMap<>();
                if (values != null) {
                    var keys = values.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        restored.put(Long.parseLong(key), values.getString(key));
                    }
                }
                JSONObject queued = draft.optJSONObject("pending");
                main.post(() -> {
                    if (!active()) return;
                    index = Math.max(0, draft.optInt("index"));
                    answers.putAll(restored);
                    pending = queued;
                    loaded.setValue(true);
                    status.setValue(false);
                });
            } catch (Exception failure) {
                main.post(() -> {
                    if (!active()) return;
                    loadFailed = true;
                    storageError();
                });
            }
        });
    }

    boolean pending() {
        return pending != null;
    }

    int emptyCount(Story.Exercise exercise) {
        return (int) exercise.blanks.stream().filter(blank -> answer(blank).trim().isEmpty()).count();
    }

    void saveDraft() {
        if (!active() || pending() || busy) return;
        write(null, null, () -> {});
    }

    void submit(Story.Exercise exercise) {
        if (!active() || busy || pending()) return;
        try {
            JSONArray values = new JSONArray();
            for (var blank : exercise.blanks) {
                String text = answer(blank).trim();
                values.put(new JSONObject().put("blankId", blank.id)
                        .put("text", text.isEmpty() ? JSONObject.NULL : text));
            }
            JSONObject payload = new JSONObject().put("attemptId", UUID.randomUUID().toString())
                    .put("storyId", storyId).put("mode", mode.name()).put("answers", values);
            busy = true;
            error = null;
            status.setValue(true);
            write(payload, null, () -> {
                pending = payload;
                busy = false;
                send();
            });
        } catch (JSONException failure) {
            storageError();
        }
    }

    void send() {
        if (!active() || busy || !pending() || receipt != null) return;
        busy = true;
        error = null;
        status.setValue(true);
        request = repository.submit(owner, pending, new Callback<Story.Result>() {
            @Override public void onSuccess(Story.Result value) {
                if (!active()) return;
                write(pending, value, () -> {
                    receipt = value;
                    busy = false;
                    result.setValue(value);
                    status.setValue(false);
                });
            }

            @Override public void onError(ApiError failure) {
                if (!active()) return;
                busy = false;
                error = failure.message;
                status.setValue(false);
            }
        });
    }

    private void write(JSONObject payload, Story.Result receipt, Runnable committed) {
        try {
            JSONObject values = new JSONObject();
            for (var entry : answers.entrySet()) values.put(Long.toString(entry.getKey()), entry.getValue());
            JSONObject snapshot = new JSONObject().put("index", index).put("answers", values).put("pending", payload).put("receipt", receipt == null ? null : encodeReceipt(receipt));
            DISK.execute(() -> {
                try {
                    store.write(snapshot);
                    main.post(() -> {
                        if (active()) committed.run();
                    });
                } catch (Exception failure) {
                    main.post(() -> {
                        if (active() && (payload != null || !busy && !pending())) storageError();
                    });
                }
            });
        } catch (JSONException failure) {
            storageError();
        }
    }

    private static JSONObject encodeReceipt(Story.Result result) throws JSONException {
        JSONArray items = new JSONArray();
        for (var item : result.review) {
            items.put(new JSONObject().put("id", item.vocabularyId)
                    .put("submitted", item.submitted == null ? JSONObject.NULL : item.submitted)
                    .put("correct", item.correct).put("matched", item.isCorrect));
        }
        return new JSONObject().put("score", result.score.toPlainString()).put("review", items);
    }

    private void storageError() {
        busy = false;
        error = "Không lưu hoặc đọc được bài làm. Vui lòng thử lại.";
        status.setValue(false);
    }

    private boolean active() {
        return !closed && owns.getAsBoolean();
    }

    @Override protected void onCleared() {
        closed = true;
        if (request != null) request.cancel();
    }

    void answer(Story.Blank blank, String text) {
        answers.put(blank.id, text);
    }

    String answer(Story.Blank blank) {
        return answers.getOrDefault(blank.id, "");
    }

    String passage(Story.Exercise exercise) {
        var matcher = MARKER.matcher(exercise.template);
        var passage = new StringBuffer();
        for (var blank : exercise.blanks) {
            matcher.find();
            String text = answer(blank);
            matcher.appendReplacement(passage, Matcher.quoteReplacement(
                    "(" + blank.position + ") " + (text.trim().isEmpty() ? "____" : text)));
        }
        return matcher.appendTail(passage).toString();
    }
}
