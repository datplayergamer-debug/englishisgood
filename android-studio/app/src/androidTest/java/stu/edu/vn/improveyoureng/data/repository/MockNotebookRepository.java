package stu.edu.vn.improveyoureng.data.repository;

import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class MockNotebookRepository implements NotebookRepository {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Long, Vocabulary> words = new LinkedHashMap<>();
    private boolean readErrorOnce, writeErrorOnce;

    public MockNotebookRepository() { this(false, false); }
    public MockNotebookRepository(boolean readErrorOnce, boolean writeErrorOnce) {
        this.readErrorOnce = readErrorOnce;
        this.writeErrorOnce = writeErrorOnce;
    }

    @Override public synchronized Request getSavedWords(Callback<Vocabulary> callback) {
        ApiError error = readErrorOnce ? unavailable() : null;
        readErrorOnce = false;
        return deliver(callback, error);
    }
    @Override public synchronized Request save(Vocabulary word, Callback<Vocabulary> callback) {
        if (word == null) return deliver(callback, invalid());
        if (writeErrorOnce) { writeErrorOnce = false; return deliver(callback, unavailable()); }
        words.putIfAbsent(word.id, word);
        return deliver(callback, null);
    }
    @Override public synchronized Request remove(long wordId, Callback<Vocabulary> callback) {
        if (wordId <= 0) return deliver(callback, invalid());
        if (writeErrorOnce) { writeErrorOnce = false; return deliver(callback, unavailable()); }
        words.remove(wordId);
        return deliver(callback, null);
    }
    private synchronized List<Vocabulary> snapshot() {
        List<Vocabulary> result = new ArrayList<>(words.values());
        Collections.reverse(result);
        return Collections.unmodifiableList(result);
    }
    private Request deliver(Callback<Vocabulary> callback, ApiError error) {
        Runnable reply = () -> {
            if (error != null) callback.onError(error);
            else callback.onSuccess(snapshot());
        };
        handler.postDelayed(reply, 450);
        return () -> handler.removeCallbacks(reply);
    }
    private static ApiError invalid() { return new ApiError("VALIDATION_ERROR", "Từ cần lưu không hợp lệ."); }
    private static ApiError unavailable() {
        return new ApiError("SERVICE_UNAVAILABLE", "Chưa cập nhật được sổ tay mẫu. Hãy thử lại.");
    }
}
