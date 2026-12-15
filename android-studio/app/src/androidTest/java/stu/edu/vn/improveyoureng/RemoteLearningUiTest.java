package stu.edu.vn.improveyoureng;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.AuthSession;
import stu.edu.vn.improveyoureng.data.remote.RemoteLearningRepositoryTest;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

public final class RemoteLearningUiTest {
    @Test public void opensPrefetchedLearningContentAfterRestartOffline() throws Exception {
        var arguments = InstrumentationRegistry.getArguments();
        String phase = arguments.getString("offlineLearning", "");
        Assume.assumeTrue("prepare".equals(phase) || "reopen".equals(phase));
        var app = (TestTopicApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        app.authRequired = true;
        var auth = new TestTopicApplication.TrackingAuth(app.getAuthRepository());
        var topics = new TestTopicApplication.TrackingRepository(app.getTopicRepository());
        app.authRepository = auth;
        app.repository = topics;
        IdlingRegistry.getInstance().register(auth.idle, topics.idle);
        try (ActivityScenario<AuthActivity> ignored = ActivityScenario.launch(AuthActivity.class)) {
            if ("prepare".equals(phase)) {
                tap(R.id.auth_login);
                fill(R.id.auth_email, arguments.getString("learningEmail"));
                login("learning-ui-test-123");
                File cache = new File(app.getNoBackupFilesDir(), "learning/" + cacheKey(BuildConfig.API_BASE_URL)
                        + "/" + app.currentUserId());
                // Wait for the background downloads without opening either lesson.
                File words = new File(cache, cacheKey("/topics/1/vocabulary"));
                File story = new File(cache, cacheKey("/stories/" + arguments.getString("learningStoryId")));
                for (int attempt = 0; attempt < 100 && !(words.isFile() && story.isFile()); attempt++) {
                    SystemClock.sleep(100);
                }
                assertTrue(words.isFile() && story.isFile());
                return;
            }
            var connectivity = app.getSystemService(android.net.ConnectivityManager.class);
            assertNull(connectivity.getActiveNetwork());
            onView(withText("Đời sống hằng ngày")).perform(click());
            onView(withText("achieve")).check(matches(isDisplayed()));
            onView(withId(R.id.open_flashcards)).perform(click());
            tap(R.id.flashcard_start);
            FlashcardFlowTest.seekCard("achieve");
            AuthScreenshot.capture(app, "offline-learning-flashcard");
            pressBack();
            pressBack();
            onView(withId(R.id.open_stories)).perform(click());
            var title = withText(org.hamcrest.Matchers.startsWith("Ten Minutes a Day"));
            for (int attempt = 0; attempt < 100; attempt++) {
                try {
                    onView(title).perform(click());
                    break;
                } catch (androidx.test.espresso.NoMatchingViewException missing) {
                    if (attempt == 99) throw missing;
                    SystemClock.sleep(100);
                }
            }
            onView(withId(R.id.story_text)).check(matches(withText(
                    org.hamcrest.Matchers.containsString("Mai wanted to speak English"))));
            AuthScreenshot.capture(app, "offline-learning-story");
        } finally {
            IdlingRegistry.getInstance().unregister(auth.idle, topics.idle);
            app.repository = null;
            app.authRepository = null;
            app.authRequired = false;
        }
    }

    private static String cacheKey(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString();
    }

    @Test public void realAndroidShowsServerWordsAndRestoresSavedNotebook() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("realLearning")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        TestTopicApplication app = (TestTopicApplication) context.getApplicationContext();
        app.authRepository = null;
        app.repository = null;
        app.notebookRepository = null;
        app.authRequired = true;
        TestTopicApplication.TrackingAuth auth = new TestTopicApplication.TrackingAuth(app.getAuthRepository());
        TestTopicApplication.TrackingRepository topics = new TestTopicApplication.TrackingRepository(app.getTopicRepository());
        TestTopicApplication.TrackingNotebook notebook = new TestTopicApplication.TrackingNotebook(app.getNotebookRepository());
        app.authRepository = auth;
        app.repository = topics;
        app.notebookRepository = notebook;
        IdlingRegistry.getInstance().register(auth.idle, topics.idle, notebook.idle);
        String phase = InstrumentationRegistry.getArguments().getString("learningRestart", "");
        String email = InstrumentationRegistry.getArguments().getString("learningEmail",
                "learning-ui-" + UUID.randomUUID() + "@example.test");
        String password = "learning-ui-test-123";
        try (ActivityScenario<AuthActivity> ignored = ActivityScenario.launch(AuthActivity.class)) {
            if ("verify".equals(phase)) {
                showNotebook();
                AuthScreenshot.capture(app, "notebook-after-process-restart");
                removeSavedWord();
                onView(withId(R.id.nav_learn)).perform(click());
                RemoteLearningRepositoryTest.revoke(app.testSessionStore().read().accessToken);
                onView(withId(R.id.nav_notebook)).perform(click());
                onView(withId(R.id.auth_password)).check(matches(isDisplayed()));
                onView(withText(R.string.auth_session_expired)).check(matches(isDisplayed()));
                assertFalse(auth.hasSession());
                return;
            }
            tap(R.id.auth_register);
            fill(R.id.auth_name, "Học viên kiểm thử");
            fill(R.id.auth_email, email);
            fill(R.id.auth_password, password);
            fill(R.id.auth_confirmation, password);
            tap(R.id.auth_submit);
            onView(withText("Đăng ký thành công. Vui lòng đăng nhập.")).check(matches(isDisplayed()));
            login(password);
            if ("save".equals(phase)) verifyShortJwtRefresh(app);
            onView(withText("Đời sống hằng ngày")).perform(click());
            onView(withId(R.id.open_flashcards)).perform(click());
            tap(R.id.flashcard_start);
            FlashcardFlowTest.seekCard("achieve");
            if ("save".equals(phase)) exerciseTts(context);
            tap(R.id.notebook_save);
            onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_remove)));
            AuthScreenshot.capture(app, "remote-flashcard");
            pressBack();
            pressBack();
            pressBack();
            showNotebook();
            AuthScreenshot.capture(app, "remote-notebook");
            if ("save".equals(phase)) return;
            onView(withId(R.id.nav_profile)).perform(click());
            onView(withId(R.id.logout_button)).perform(click());
            tap(R.id.auth_login);
            fill(R.id.auth_email, email);
            login(password);
            showNotebook();

            // Reopen through the launcher and restore the encrypted session.
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    context.startActivity(new Intent(context, AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            showNotebook();
            removeSavedWord();
            onView(withId(R.id.nav_profile)).perform(click());
            onView(withId(R.id.logout_button)).perform(click());
        } finally {
            IdlingRegistry.getInstance().unregister(auth.idle, topics.idle, notebook.idle);
            app.authRepository = null;
            app.authRequired = false;
            app.repository = null;
            app.notebookRepository = null;
        }
    }

    private void verifyShortJwtRefresh(TestTopicApplication app) {
        AuthSession before = app.testSessionStore().read();
        assertNotNull(before);
        long remaining = before.expiresAt - System.currentTimeMillis();
        assertTrue("Use the temporary backend with --auth.access-seconds=25", remaining > 0 && remaining < 30_000);
        SystemClock.sleep(remaining + 6500);
        onView(withId(R.id.nav_notebook)).perform(click());
        onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));
        assertFalse("Refresh token was not rotated", before.refreshToken.equals(app.testSessionStore().read().refreshToken));
        onView(withId(R.id.nav_learn)).perform(click());
    }

    private void exerciseTts(Context context) {
        AtomicReference<String> status = new AtomicReference<>();
        for (int attempt = 0; attempt < 12; attempt++) {
            onView(withId(R.id.flashcard_tts_status)).check((view, missing) -> {
                if (missing != null) throw missing;
                status.set(((TextView) view).getText().toString());
            });
            if (!context.getString(R.string.tts_preparing).equals(status.get())) break;
            SystemClock.sleep(500);
        }
        android.util.Log.i("Learning25Proof", status.get());
        if (context.getString(R.string.tts_ready).equals(status.get())) tap(R.id.flashcard_speak);
    }

    private void removeSavedWord() {
        onView(withText("achieve")).perform(click());
        onView(withId(R.id.word)).check(matches(withText("achieve")));
        tap(R.id.notebook_save);
        onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_save)));
        pressBack();
        onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));
    }

    private void login(String password) {
        fill(R.id.auth_password, password);
        tap(R.id.auth_submit);
        onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
    }

    private void showNotebook() {
        onView(withId(R.id.nav_notebook)).perform(click());
        onView(withId(R.id.notebook_count)).check(matches(withText("1 từ đã lưu")));
        onView(withText("achieve")).check(matches(isDisplayed()));
    }

    private void tap(int id) { onView(withId(id)).perform(scrollTo(), click()); }
    private void fill(int id, String value) {
        onView(withId(id)).perform(scrollTo(), replaceText(value), closeSoftKeyboard());
    }
}
