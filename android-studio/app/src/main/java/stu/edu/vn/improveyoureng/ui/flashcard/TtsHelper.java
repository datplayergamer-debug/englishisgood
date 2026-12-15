package stu.edu.vn.improveyoureng.ui.flashcard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

public final class TtsHelper implements AutoCloseable {
    public enum Status { INITIALIZING, READY, SPEAKING, UNAVAILABLE, PLAYBACK_ERROR }

    public interface Callbacks {
        void onInit(boolean success);
        void onStart(String id);
        void onDone(String id);
        void onError(String id);
    }
    public interface Engine {
        boolean prepareEnglish();
        boolean speak(String word, String id);
        boolean stop();
        void shutdown();
    }
    public interface EngineFactory { Engine create(Callbacks callbacks); }

    private Engine engine;
    private Consumer<Status> listener;
    private Status status = Status.INITIALIZING;
    private boolean ready, closed;
    private long sequence;
    private String activeId;

    public TtsHelper(Context context, Consumer<Status> listener) {
        this(callbacks -> new AndroidEngine(context.getApplicationContext(), callbacks),
                new Handler(Looper.getMainLooper())::post, listener);
    }

    // Executor phải đưa callback vào hàng đợi main thread; engine giả giúp kiểm tra lỗi mà không đổi cài đặt thiết bị.
    public TtsHelper(EngineFactory factory, Executor main, Consumer<Status> listener) {
        this.listener = listener;
        try {
            engine = factory.create(new Callbacks() {
                @Override public void onInit(boolean success) {
                    main.execute(() -> {
                        if (closed || status != Status.INITIALIZING) return;
                        try { ready = success && engine.prepareEnglish(); }
                        catch (RuntimeException error) { ready = false; }
                        update(ready ? Status.READY : Status.UNAVAILABLE);
                    });
                }
                @Override public void onStart(String id) { post(id, Status.SPEAKING); }
                @Override public void onDone(String id) { post(id, Status.READY); }
                @Override public void onError(String id) { post(id, Status.PLAYBACK_ERROR); }
                private void post(String id, Status next) {
                    main.execute(() -> {
                        if (closed || activeId == null || !activeId.equals(id)) return;
                        if (next != Status.SPEAKING) activeId = null;
                        update(next);
                    });
                }
            });
        } catch (RuntimeException error) { update(Status.UNAVAILABLE); }
    }

    public Status getStatus() { return status; }

    private void update(Status next) {
        if (closed || status == next) return;
        status = next;
        if (listener != null) listener.accept(next);
    }

    public void speak(String word) {
        if (closed || !ready || word == null || word.trim().isEmpty()) return;
        String id = Long.toString(++sequence);
        activeId = id;
        update(Status.SPEAKING);
        try {
            if (engine.speak(word, id)) return;
        } catch (RuntimeException error) { /* Engine có thể mất kết nối sau khi khởi tạo. */ }
        activeId = null;
        update(Status.PLAYBACK_ERROR);
    }

    public void stop() {
        if (closed) return;
        activeId = null;
        if (!ready) return;
        try {
            if (engine != null && !engine.stop()) {
                update(ready ? Status.PLAYBACK_ERROR : Status.UNAVAILABLE);
                return;
            }
        }
        catch (RuntimeException error) {
            update(ready ? Status.PLAYBACK_ERROR : Status.UNAVAILABLE);
            return;
        }
        if (ready) update(Status.READY);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        activeId = null;
        listener = null;
        if (engine == null) return;
        try {
            try { engine.stop(); }
            finally { engine.shutdown(); }
        } catch (RuntimeException ignored) { /* Không cập nhật Activity đã bị hủy. */ }
    }

    private static final class AndroidEngine implements Engine {
        private final TextToSpeech tts;
        private final Callbacks callbacks;
        AndroidEngine(Context context, Callbacks callbacks) {
            this.callbacks = callbacks;
            tts = new TextToSpeech(context, code -> callbacks.onInit(code == TextToSpeech.SUCCESS));
        }
        @Override public boolean prepareEnglish() {
            if (tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { callbacks.onStart(id); }
                @Override public void onDone(String id) { callbacks.onDone(id); }
                @Override public void onError(String id) { callbacks.onError(id); }
                @Override public void onError(String id, int code) { callbacks.onError(id); }
                @Override public void onStop(String id, boolean interrupted) { callbacks.onDone(id); }
            }) != TextToSpeech.SUCCESS || tts.isLanguageAvailable(Locale.ENGLISH) < TextToSpeech.LANG_AVAILABLE
                    || tts.setLanguage(Locale.ENGLISH) < TextToSpeech.LANG_AVAILABLE) return false;
            Voice voice = tts.getVoice();
            return voice != null && "en".equals(voice.getLocale().getLanguage());
        }
        @Override public boolean speak(String word, String id) {
            return tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS;
        }
        @Override public boolean stop() { return tts.stop() == TextToSpeech.SUCCESS; }
        @Override public void shutdown() { tts.shutdown(); }
    }
}
