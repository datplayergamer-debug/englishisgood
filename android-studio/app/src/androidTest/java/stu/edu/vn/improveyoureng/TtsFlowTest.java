package stu.edu.vn.improveyoureng;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import stu.edu.vn.improveyoureng.data.repository.MockTopicRepository;
import stu.edu.vn.improveyoureng.ui.flashcard.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class TtsFlowTest {
    private TestTopicApplication app;
    private Context context;
    private TestTopicApplication.TrackingRepository repository;
    private final List<FakeEngine> engines = new ArrayList<>();
    private boolean autoInit = true, english = true;

    @Before public void prepare() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        app = (TestTopicApplication) context.getApplicationContext();
        repository = new TestTopicApplication.TrackingRepository(new MockTopicRepository());
        app.repository = repository;
        IdlingRegistry.getInstance().register(repository.idle);
        app.ttsEngineFactory = callbacks -> {
            FakeEngine engine = new FakeEngine(callbacks, english);
            engines.add(engine);
            if (autoInit) new Handler(Looper.getMainLooper()).post(() -> callbacks.onInit(true));
            return engine;
        };
    }
    @After public void cleanup() {
        app.ttsEngineFactory = null;
        IdlingRegistry.getInstance().unregister(repository.idle);
    }
    private Intent cards() {
        return FlashcardIntroActivity.intent(context, 1, "Đời sống hằng ngày").setClass(context, FlashcardActivity.class);
    }
    private void tap(int id) { onView(withId(id)).perform(scrollTo(), click()); }
    private void capture(String name) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        java.util.concurrent.CountDownLatch drawn = new java.util.concurrent.CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                android.view.Choreographer.getInstance().postFrameCallback(first ->
                        android.view.Choreographer.getInstance().postFrameCallback(second -> drawn.countDown())));
        try { assertTrue(drawn.await(2, java.util.concurrent.TimeUnit.SECONDS)); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new AssertionError(error); }
        File dir = new File(AuthScreenshot.directory(app), "tts");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        AuthScreenshot.capture(app, "tts/" + name);
    }

    @Test public void bothFacesSpeakEnglishAndSwitchingStopsPreviousWord() {
        try (ActivityScenario<FlashcardActivity> screen = ActivityScenario.launch(cards())) {
            onView(withId(R.id.flashcard_speak)).check(matches(isEnabled()));
            onView(withId(R.id.flashcard_speak)).perform(scrollTo()); capture("fake-ready");
            assertTrue(engines.get(0).words.isEmpty());
            String first = FlashcardFlowTest.viewText(R.id.flashcard_word);
            tap(R.id.flashcard_speak);
            FakeEngine engine = engines.get(0);
            assertEquals(first, engine.words.get(0));
            tap(R.id.flashcard_flip); tap(R.id.flashcard_speak);
            assertEquals(first, engine.words.get(1));
            String oldId = engine.id;
            int stops = engine.stops;
            tap(R.id.flashcard_next);
            String second = FlashcardFlowTest.viewText(R.id.flashcard_word);
            assertTrue(engine.stops > stops);
            screen.onActivity(activity -> engine.callbacks.onError(oldId));
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_ready)));
            tap(R.id.flashcard_speak); tap(R.id.flashcard_speak);
            assertEquals(second, engine.words.get(2));
            assertEquals(second, engine.words.get(3));
            assertEquals(4, engine.words.size());
        }
        assertEquals(1, engines.get(0).shutdowns);
    }

    @Test public void missingVoiceDoesNotBlockLearningOrResult() {
        english = false;
        try (ActivityScenario<FlashcardActivity> screen = ActivityScenario.launch(cards())) {
            onView(withId(R.id.flashcard_speak)).check(matches(not(isEnabled())));
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_unavailable)));
            onView(withId(R.id.flashcard_tts_status)).perform(scrollTo()); capture("fake-missing-voice");
            tap(R.id.flashcard_flip);
            onView(withId(R.id.flashcard_face)).check(matches(withText(R.string.flashcard_back)));
            for (int i = 0; i < 6; i++) tap(R.id.flashcard_next);
            onView(withId(R.id.flashcard_result_count)).check(matches(withText("6 / 6")));
            assertTrue(engines.get(0).words.isEmpty());
        }
    }

    @Test public void playbackFailureHasInlineRetryAndKeepsCurrentCard() {
        try (ActivityScenario<FlashcardActivity> screen = ActivityScenario.launch(cards())) {
            String word = FlashcardFlowTest.viewText(R.id.flashcard_word);
            screen.onActivity(activity -> engines.get(0).accept = false);
            tap(R.id.flashcard_speak);
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_playback_error)));
            onView(withId(R.id.flashcard_speak)).check(matches(isEnabled()));
            onView(withId(R.id.flashcard_tts_status)).perform(scrollTo()); capture("fake-playback-error");
            screen.onActivity(activity -> engines.get(0).accept = true);
            tap(R.id.flashcard_speak);
            screen.onActivity(activity -> engines.get(0).callbacks.onError(engines.get(0).id));
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_playback_error)));
            tap(R.id.flashcard_speak);
            screen.onActivity(activity -> engines.get(0).callbacks.onDone(engines.get(0).id));
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_ready)));
            onView(withId(R.id.flashcard_word)).check(matches(withText(word)));
        }
    }

    @Test public void recreateWhileInitializingOrSpeakingIgnoresOldEngineAndDoesNotAutoSpeak() {
        autoInit = false;
        try (ActivityScenario<FlashcardActivity> screen = ActivityScenario.launch(cards())) {
            onView(withId(R.id.flashcard_speak)).check(matches(not(isEnabled())));
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_preparing)));
            onView(withId(R.id.flashcard_tts_status)).perform(scrollTo()); capture("fake-initializing");
            FakeEngine old = engines.get(0);
            screen.recreate();
            assertEquals(1, old.shutdowns);
            screen.onActivity(activity -> old.callbacks.onInit(true));
            onView(withId(R.id.flashcard_speak)).check(matches(not(isEnabled())));
            assertEquals(0, old.prepares);
            screen.onActivity(activity -> engines.get(1).callbacks.onInit(true));
            tap(R.id.flashcard_next); tap(R.id.flashcard_flip); tap(R.id.flashcard_speak);
            String meaning = FlashcardFlowTest.viewText(R.id.flashcard_word);
            screen.recreate();
            assertEquals(1, engines.get(1).shutdowns);
            screen.onActivity(activity -> engines.get(2).callbacks.onInit(true));
            onView(withId(R.id.flashcard_progress)).check(matches(withText("2 / 6 · Đời sống hằng ngày")));
            onView(withId(R.id.flashcard_word)).check(matches(withText(meaning)));
            assertTrue(engines.get(2).words.isEmpty());
        }
    }

    @Test public void backgroundStopsAndResumeNeverRestartsAudio() {
        try (ActivityScenario<FlashcardActivity> screen = ActivityScenario.launch(cards())) {
            tap(R.id.flashcard_speak);
            FakeEngine engine = engines.get(0);
            String id = engine.id; int stops = engine.stops;
            screen.moveToState(Lifecycle.State.CREATED);
            assertTrue(engine.stops > stops);
            screen.moveToState(Lifecycle.State.RESUMED);
            screen.onActivity(activity -> engine.callbacks.onError(id));
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_ready)));
            assertEquals(1, engine.words.size());
        }
        assertEquals(1, engines.get(0).shutdowns);
    }

    private static final class FakeEngine implements TtsHelper.Engine {
        final TtsHelper.Callbacks callbacks;
        final boolean english;
        final List<String> words = new ArrayList<>();
        String id;
        boolean accept = true;
        int prepares, stops, shutdowns;
        FakeEngine(TtsHelper.Callbacks callbacks, boolean english) { this.callbacks = callbacks; this.english = english; }
        @Override public boolean prepareEnglish() { prepares++; return english; }
        @Override public boolean speak(String word, String id) { words.add(word); this.id = id; return accept; }
        @Override public boolean stop() { stops++; return true; }
        @Override public void shutdown() { shutdowns++; }
    }
}
