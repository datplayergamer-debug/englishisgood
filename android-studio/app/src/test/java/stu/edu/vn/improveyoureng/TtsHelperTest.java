package stu.edu.vn.improveyoureng;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.Test;
import stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper;
import static org.junit.Assert.*;
import static stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper.Status.*;

public final class TtsHelperTest {
    private final Queue<Runnable> main = new ArrayDeque<>();
    private final List<TtsHelper.Status> changes = new ArrayList<>();
    private final FakeEngine engine = new FakeEngine();
    private final TtsHelper helper = new TtsHelper(callbacks -> {
        engine.callbacks = callbacks; return engine;
    }, main::add, changes::add);
    private void drain() { while (!main.isEmpty()) main.remove().run(); }
    private void ready() { engine.callbacks.onInit(true); drain(); }

    @Test public void initializationIsAsyncAndEnglishMustBeConfigured() {
        helper.speak("achieve");
        assertNull(engine.word);
        engine.callbacks.onInit(true);
        assertEquals(INITIALIZING, helper.getStatus());
        assertTrue(changes.isEmpty());
        drain();
        assertEquals(READY, helper.getStatus());
        assertEquals(1, engine.prepares);
        helper.speak("achieve");
        assertEquals("achieve", engine.word);
        assertEquals(SPEAKING, helper.getStatus());
        engine.callbacks.onDone(engine.id);
        drain();
        assertEquals(READY, helper.getStatus());
    }

    @Test public void missingEnglishOnlyDisablesSpeech() {
        engine.english = false; ready();
        assertEquals(UNAVAILABLE, helper.getStatus());
        helper.speak("achieve");
        assertNull(engine.word);
    }

    @Test public void initializationFailureDoesNotConfigureOrSpeak() {
        engine.callbacks.onInit(false); drain();
        assertEquals(UNAVAILABLE, helper.getStatus());
        assertEquals(0, engine.prepares);
        helper.speak("achieve"); assertNull(engine.word);
    }

    @Test public void stoppingBeforeServiceIsBoundDoesNotCancelInitialization() {
        engine.stopAccepted = false;
        helper.stop();
        assertEquals(INITIALIZING, helper.getStatus());
        assertEquals(0, engine.stops);
        ready();
        assertEquals(READY, helper.getStatus());
    }

    @Test public void newUtteranceIgnoresPreviousCallbacksAndPlaybackErrorsCanRetry() {
        ready();
        helper.speak("achieve"); String old = engine.id;
        helper.speak("confident"); String current = engine.id;
        assertNotEquals(old, current);
        assertEquals("confident", engine.word);
        engine.callbacks.onError(old); engine.callbacks.onDone(old); drain();
        assertEquals(SPEAKING, helper.getStatus());
        engine.callbacks.onError(current); drain();
        assertEquals(PLAYBACK_ERROR, helper.getStatus());
        engine.callbacks.onStart(current); drain();
        assertEquals(PLAYBACK_ERROR, helper.getStatus());
        helper.speak("confident");
        assertEquals(SPEAKING, helper.getStatus());
        engine.callbacks.onDone(engine.id); drain();
        assertEquals(READY, helper.getStatus());
    }

    @Test public void rejectedOrThrownSpeakIsAnErrorWithoutLosingReadiness() {
        ready(); engine.accept = false;
        helper.speak("achieve");
        assertEquals(PLAYBACK_ERROR, helper.getStatus());
        engine.accept = true; engine.throwSpeak = true;
        helper.speak("achieve");
        assertEquals(PLAYBACK_ERROR, helper.getStatus());
        engine.throwSpeak = false; helper.speak("achieve");
        assertEquals(SPEAKING, helper.getStatus());
    }

    @Test public void stopInvalidatesCallbacksAndCloseIsIdempotent() {
        ready(); helper.speak("achieve"); String id = engine.id;
        helper.stop();
        assertEquals(1, engine.stops);
        engine.callbacks.onError(id); engine.callbacks.onStart(id); drain();
        assertEquals(READY, helper.getStatus());
        helper.close(); int count = changes.size();
        helper.close(); helper.speak("later"); helper.stop();
        engine.callbacks.onInit(true); engine.callbacks.onError(id); drain();
        assertEquals(count, changes.size());
        assertEquals(1, engine.shutdowns);
        assertEquals(2, engine.stops);
        assertEquals("achieve", engine.word);
    }

    @Test public void closeBeforeInitAndQueuedCallbacksCannotTouchClosedListener() {
        engine.callbacks.onInit(true);
        helper.close(); drain();
        assertEquals(0, engine.prepares);
        assertTrue(changes.isEmpty());
        assertEquals(1, engine.shutdowns);
    }

    @Test public void serviceExceptionsDoNotCrashAndShutdownStillRunsIfStopFails() {
        engine.throwPrepare = true; ready();
        assertEquals(UNAVAILABLE, helper.getStatus());
        engine.throwStop = true; helper.close();
        assertEquals(1, engine.shutdowns);
        TtsHelper unavailable = new TtsHelper(callbacks -> { throw new IllegalStateException("missing engine"); },
                main::add, changes::add);
        assertEquals(UNAVAILABLE, unavailable.getStatus());
        unavailable.close();
    }

    @Test public void rejectedStopReportsErrorAndNeverAcceptsLateCompletion() {
        ready(); helper.speak("achieve"); String id = engine.id;
        engine.stopAccepted = false; helper.stop();
        assertEquals(PLAYBACK_ERROR, helper.getStatus());
        engine.callbacks.onDone(id); drain();
        assertEquals(PLAYBACK_ERROR, helper.getStatus());
        engine.stopAccepted = true; helper.stop();
        assertEquals(READY, helper.getStatus());
    }

    private static final class FakeEngine implements TtsHelper.Engine {
        TtsHelper.Callbacks callbacks;
        boolean english = true, accept = true, stopAccepted = true, throwSpeak, throwPrepare, throwStop;
        String word, id;
        int prepares, stops, shutdowns;
        @Override public boolean prepareEnglish() {
            prepares++;
            if (throwPrepare) throw new IllegalStateException("service lost");
            return english;
        }
        @Override public boolean speak(String word, String id) {
            if (throwSpeak) throw new IllegalStateException("service lost");
            this.word = word; this.id = id; return accept;
        }
        @Override public boolean stop() {
            stops++;
            if (throwStop) throw new IllegalStateException("service lost");
            return stopAccepted;
        }
        @Override public void shutdown() { shutdowns++; }
    }
}
