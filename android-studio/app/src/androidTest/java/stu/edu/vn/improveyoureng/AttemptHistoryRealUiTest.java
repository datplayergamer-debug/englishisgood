package stu.edu.vn.improveyoureng;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.*;

public final class AttemptHistoryRealUiTest {
    @Test public void opensSavedStoryFromProfileAndReturnsToHistory() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("realAuth")));
        var app = (TestTopicApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        var auth = app.getAuthRepository();
        String email = "history-ui-" + UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        AttemptHistoryRealUiTest.<Void>await(cb -> auth.register("Học viên kiểm thử", email, password, cb));
        AttemptHistoryRealUiTest.<UserProfile>await(cb -> auth.login(email, password, cb));
        app.authRequired = true;
        try {
            var repo = app.getStoryRepository();
            var stories = AttemptHistoryRealUiTest.<java.util.List<Story.Summary>>await(cb -> repo.list(1, cb));
            var story = stories.get(0);
            var exercise = AttemptHistoryRealUiTest.<Story.Exercise>await(cb -> repo.exercise(story.id, Story.Mode.HARD, cb));
            try (var screen = ActivityScenario.launch(MainActivity.class)) {
                onView(withId(R.id.nav_profile)).perform(click());
                onView(withId(R.id.open_attempt_history)).perform(scrollTo(), click());
                visible(withId(R.id.attempt_empty));
                pressBack();

                JSONArray answers = new JSONArray();
                for (var blank : exercise.blanks) {
                    answers.put(new JSONObject().put("blankId", blank.id).put("text", JSONObject.NULL));
                }
                JSONObject payload = new JSONObject().put("attemptId", UUID.randomUUID().toString())
                        .put("storyId", story.id).put("mode", "HARD").put("answers", answers);
                AttemptHistoryRealUiTest.<Story.Result>await(cb -> repo.submit(app.currentUserId(), payload, cb));

                onView(withId(R.id.open_attempt_history)).perform(scrollTo(), click());
                visible(withText(story.title));
                visible(withText(startsWith("Truyện · Khó · 0,00 / 10")));
                AuthScreenshot.capture(app, "attempt-52-history");
                onView(withText(story.title)).perform(click());
                visible(withText(R.string.attempt_detail));
                visible(withText(startsWith("Ô 1 ·")));
                visible(withText(story.title));
                visible(withText(startsWith("Truyện · Khó · 0,00 / 10")));
                AuthScreenshot.capture(app, "attempt-52-detail");
                pressBack();
                visible(withText(story.title));
            }
        } finally {
            app.authRequired = false;
            AttemptHistoryRealUiTest.<String>await(auth::logout);
        }
    }

    private static void visible(org.hamcrest.Matcher<android.view.View> matcher) {
        for (int retry = 0; ; retry++) {
            try {
                onView(matcher).check(matches(isDisplayed()));
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException pending) {
                if (retry >= 50) throw pending;
                android.os.SystemClock.sleep(100);
            }
        }
    }

    private static <T> T await(Consumer<Callback<T>> start) throws InterruptedException {
        var done = new CountDownLatch(1);
        var result = new AtomicReference<T>();
        var error = new AtomicReference<ApiError>();
        start.accept(new Callback<T>() {
            @Override public void onSuccess(T value) { result.set(value); done.countDown(); }
            @Override public void onError(ApiError failure) { error.set(failure); done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        assertNull(error.get() == null ? "" : error.get().code, error.get());
        return result.get();
    }
}
