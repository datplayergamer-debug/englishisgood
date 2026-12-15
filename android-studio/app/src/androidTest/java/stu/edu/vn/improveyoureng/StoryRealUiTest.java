package stu.edu.vn.improveyoureng;

import android.os.SystemClock;
import stu.edu.vn.improveyoureng.ui.story.StoryExerciseActivity;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.ui.home.TopicDetailActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryReadActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryResultActivity;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.Assert.*;

public final class StoryRealUiTest {
    private final TestTopicApplication app = (TestTopicApplication)
            InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();

    @Test public void readsAndExercisesBothModesWithRealBackend() throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("storyReal")));
        app.authRequired = true;
        try {
            login();
            try (var screen = topic(2)) {
                awaitText(R.id.detail_count, null);
                screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.open_stories).performClick()));
                awaitText(R.id.story_empty, "Chủ đề này chưa có truyện.");
                pressBack();
            }
            try (var screen = topic(1)) {
                awaitText(R.id.detail_count, null);
                screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.open_stories).performClick()));
                awaitText(R.id.story_heading, "Ten Minutes a Day");
                awaitText(R.id.story_translation_heading, "Bản dịch tiếng Việt");
                onView(withId(R.id.story_translation)).perform(scrollTo())
                        .check(matches(withText(containsString("Mai muốn nói tiếng Anh"))));
                AuthScreenshot.capture(app, "story-43-read-vi");
                recreateExercise();
                awaitText(R.id.story_heading, "Ten Minutes a Day");
                openMode("Luyện ở mức Dễ");
                awaitText(R.id.story_progress, "Ô 1/5");
                onView(allOf(withText("goal"), isDescendantOfA(withId(R.id.story_bank)))).perform(scrollTo(), click());
                tap(R.id.story_next);
                awaitText(R.id.story_progress, "Ô 2/5");
                tap(R.id.story_previous);
                onView(allOf(withText("goal"), isDescendantOfA(withId(R.id.story_bank)))).check(matches(isChecked()));
                AuthScreenshot.capture(app, "story-43-easy");
                pressBack();

                openMode("Thử mức Khó");
                awaitText(R.id.story_progress, "Ô 1/5");
                onView(withId(R.id.story_answer)).perform(scrollTo(), click(), typeText("goal"), pressImeActionButton());
                awaitText(R.id.story_progress, "Ô 2/5");
                onView(withId(R.id.story_answer)).perform(scrollTo(), click(), typeText("habit"), closeSoftKeyboard());
                recreateExercise();
                awaitText(R.id.story_progress, "Ô 2/5");
                awaitText(R.id.story_answer, "habit");
                tap(R.id.story_previous);
                awaitText(R.id.story_answer, "goal");
                AuthScreenshot.capture(app, "story-43-hard");
                pressBack();
                awaitText(R.id.story_heading, "Ten Minutes a Day");
            }

            try (var screen = topic(Long.MAX_VALUE)) {
                screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.open_stories).performClick()));
                awaitText(R.id.error_message, null);
                onView(withId(R.id.retry_button)).perform(click());
                awaitText(R.id.error_message, null);
                pressBack();
            }

            var result = new Story.Result(new BigDecimal("5.00"), Arrays.asList(
                    new Story.Review("goal", "goal", true), new Story.Review(null, "habit", false)));
            try (var ignored = ActivityScenario.launch(StoryResultActivity.intent(app, app.currentUserId(), result))) {
                awaitText(R.id.story_score, "5,00 / 10");
                awaitText(R.id.story_progress, "Đúng 1/2 ô");
                tap(R.id.story_review);
                var reviewWindow = new AtomicReference<android.view.View>();
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    var activities = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED);
                    var review = activities.stream()
                            .filter(stu.edu.vn.improveyoureng.ui.story.StoryReviewActivity.class::isInstance)
                            .findFirst().orElseThrow();
                    reviewWindow.set(review.getWindow().getDecorView());
                });
                onView(withText(containsString("Bạn điền: Bỏ trống")))
                        .inRoot(withDecorView(sameInstance(reviewWindow.get())))
                        .check(matches(isDisplayed()));
                pressBack();
                awaitText(R.id.story_score, "5,00 / 10");
            }
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void showsAdminPublicationAndPreservesOriginalReview() throws Exception {
        String phase = InstrumentationRegistry.getArguments().getString("storyPublication");
        org.junit.Assume.assumeTrue(Arrays.asList("original", "replacement", "hidden").contains(phase));
        boolean original = "original".equals(phase);
        boolean hidden = "hidden".equals(phase);
        boolean acceptance = "true".equals(InstrumentationRegistry.getArguments().getString("storyAcceptance"));
        String version = acceptance ? "9.3" : "9.2";
        String evidence = acceptance ? "story-93-" : "story-92-";
        String firstTitle = "Story " + version + " Original";
        String nextTitle = "Story " + version + " Replacement";
        app.authRequired = true;
        try {
            if (original) login();
            assertTrue(app.currentUserId() > 0);
            var published = this.<java.util.List<Story.Summary>>auth(cb -> app.getStoryRepository().list(1, cb));
            if (!original) assertFalse(published.stream().anyMatch(item -> item.title.equals(firstTitle)));
            if (hidden) assertFalse(published.stream().anyMatch(item -> item.title.equals(nextTitle)));
            String expectedTitle = hidden ? "Ten Minutes a Day" : original ? firstTitle : nextTitle;
            var target = published.stream().filter(item -> item.title.equals(expectedTitle)).findFirst().orElseThrow();
            try (var reading = ActivityScenario.launch(
                    StoryReadActivity.intent(app, app.currentUserId(), 1, target.id, null))) {
                awaitText(R.id.story_heading, expectedTitle);
                AuthScreenshot.capture(app, evidence + phase);
                if (!hidden) {
                    if (original) {
                        openMode("Luyện ở mức Dễ");
                        awaitText(R.id.story_progress, "Ô 1/5");
                        onView(allOf(withText("goal"), isDescendantOfA(withId(R.id.story_bank))))
                                .perform(scrollTo(), click());
                        submitOneCorrectAnswer();
                        if (acceptance) {
                            captureReview("goal", evidence + "first-review");
                            pressBack();
                        }
                        pressBack();
                        pressBack();
                    } else {
                        String changed = acceptance ? "two goals" : "a new goal";
                        onView(withId(R.id.story_text)).check(matches(withText(containsString(changed))));
                        if (acceptance) {
                            openMode("Thử mức Khó");
                            awaitText(R.id.story_progress, "Ô 1/5");
                            onView(withId(R.id.story_answer)).perform(scrollTo(), replaceText("goals"), closeSoftKeyboard());
                            submitOneCorrectAnswer();
                            captureReview("goals", evidence + "new-review");
                            pressBack();
                            pressBack();
                        }
                        pressBack();
                    }
                }
            }
            if (!original) {
                try (var ignored = ActivityScenario.launch(stu.edu.vn.improveyoureng.ui.story.StoryHistoryActivity
                        .intent(app, app.currentUserId()))) {
                    awaitText(R.id.story_list, null);
                    if (acceptance) {
                        onView(withText(containsString(nextTitle))).check(matches(withText(containsString("Khó · 2,00"))));
                    }
                    var old = onView(withText(containsString(firstTitle)));
                    old.check(matches(withText(containsString("2,00")))).perform(click());
                    awaitText(R.id.story_score, "2,00 / 10");
                    captureReview("goal", evidence + "old-review-" + phase);
                    pressBack();
                    pressBack();
                }
            }
        } finally {
            app.authRequired = false;
        }
    }

    private void submitOneCorrectAnswer() {
        tap(R.id.story_check);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            var activity = (StoryExerciseActivity) ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED).iterator().next();
            var dialog = (stu.edu.vn.improveyoureng.ui.story.StorySubmitDialog)
                    activity.getSupportFragmentManager().getFragments().stream()
                            .filter(stu.edu.vn.improveyoureng.ui.story.StorySubmitDialog.class::isInstance)
                            .findFirst().orElseThrow();
            var confirm = (androidx.appcompat.app.AlertDialog) dialog.requireDialog();
            assertTrue(confirm.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
        });
        awaitText(R.id.story_score, "2,00 / 10");
    }

    private void captureReview(String expected, String screenshot) {
        tap(R.id.story_review);
        var review = new AtomicReference<String>();
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        for (int attempt = 0; attempt < 40 && review.get() == null; attempt++) {
            instrumentation.runOnMainSync(() -> {
                var screen = ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED).stream()
                        .filter(stu.edu.vn.improveyoureng.ui.story.StoryReviewActivity.class::isInstance)
                        .findFirst().orElse(null);
                if (screen == null) return;
                var rows = (androidx.recyclerview.widget.RecyclerView) screen.findViewById(R.id.story_list);
                var first = rows.findViewHolderForAdapterPosition(0);
                if (first == null) return;
                var answer = (android.widget.TextView) first.itemView.findViewById(R.id.story_review_text);
                review.set(answer.getText().toString());
            });
            if (review.get() == null) SystemClock.sleep(150);
        }
        assertNotNull("Missing original review row", review.get());
        assertTrue(review.get().contains("Ô 1 · Đúng"));
        assertTrue(review.get().contains("Bạn điền: " + expected + "\n"));
        assertTrue(review.get().endsWith("Đáp án: " + expected));
        AuthScreenshot.capture(app, screenshot);

    }

    @Test public void submitsStoriesAndRecoversPendingAfterRestart() throws Exception {
        String phase = InstrumentationRegistry.getArguments().getString("storySubmit");
        org.junit.Assume.assumeTrue("queue".equals(phase) || "resume".equals(phase));
        app.authRequired = true;
        try {
            if ("queue".equals(phase)) login();
            assertTrue(app.currentUserId() > 0);
            boolean history = "true".equals(InstrumentationRegistry.getArguments().getString("storyHistory"));
            if (history && "resume".equals(phase)) checkHistory("Dễ", 1, false);
            try (var screen = topic(1)) {
                awaitText(R.id.detail_count, null);
                screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.open_stories).performClick()));
                awaitText(R.id.story_heading, "Ten Minutes a Day");
                if ("queue".equals(phase)) {
                    onView(withId(R.id.story_text)).check(matches(isDisplayed()));
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                        var activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
                        var passage = (android.widget.TextView) activity.findViewById(R.id.story_text);
                        var text = (android.text.Spanned) passage.getText();
                        text.getSpans(0, text.length(), android.text.style.ClickableSpan.class)[0].onClick(passage);
                    });
                    awaitText(R.id.word, "goal");
                    onView(withId(R.id.flashcard_speak)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
                    pressBack();
                    openMode("Luyện ở mức Dễ");
                    awaitText(R.id.story_progress, "Ô 1/5");
                    onView(allOf(withText("goal"), isDescendantOfA(withId(R.id.story_bank)))).perform(scrollTo(), click());
                    tap(R.id.story_check);
                    onView(withText(containsString("Còn 4 ô bỏ trống"))).check(matches(isDisplayed()));
                    onView(withText(R.string.story_submit)).perform(click());
                    awaitText(R.id.story_score, "2,00 / 10");
                    tap(R.id.story_review);
                    tapFirstSave();
                    AuthScreenshot.capture(app, "story-44-review");
                    pressBack();
                    pressBack();
                    pressBack();
                    openMode("Luyện ở mức Dễ");
                    awaitText(R.id.story_progress, "Ô 1/5");
                    onView(allOf(withText("goal"), isDescendantOfA(withId(R.id.story_bank))))
                            .check(matches(isNotChecked()));
                    pressBack();
                    openMode("Thử mức Khó");
                    awaitText(R.id.story_progress, "Ô 1/5");
                    onView(withId(R.id.story_answer)).perform(click(), typeText("goal"), closeSoftKeyboard());
                    android.util.Log.i("Story44", "CUT_CONNECTION");
                    SystemClock.sleep(4000);
                    tap(R.id.story_check);
                    onView(withText(R.string.story_submit)).perform(click());
                    awaitText(R.id.story_resend, "Gửi lại");
                    AuthScreenshot.capture(app, "story-44-pending");
                } else {
                    openMode("Thử mức Khó");
                    awaitText(R.id.story_resend, "Gửi lại");
                    tap(R.id.story_resend);
                    awaitText(R.id.story_score, "2,00 / 10");
                    AuthScreenshot.capture(app, "story-44-result");
                    pressBack();
                    awaitText(R.id.story_submission_status, "Đã nộp bài");
                    tap(R.id.story_resend);
                    awaitText(R.id.story_score, "2,00 / 10");
                    pressBack();
                    pressBack();
                    openMode("Thử mức Khó");
                    awaitText(R.id.story_progress, "Ô 1/5");
                    awaitText(R.id.story_answer, "");
                    pressBack();
                }
            }
            if (history && "resume".equals(phase)) {
                checkHistory("Khó", 2, true);
                login();
                checkHistory(null, 0, false);
            }
        } finally {
            app.authRequired = false;
        }
    }

    private void checkHistory(String mode, int count, boolean review) {
        try (var main = ActivityScenario.launch(stu.edu.vn.improveyoureng.ui.story.StoryHistoryActivity
                .intent(app, app.currentUserId()))) {
            awaitText(R.id.story_list, null);
            if (count == 0) {
                awaitText(R.id.story_empty, "Bạn chưa nộp bài truyện nào.");
            } else {
                onView(withText(containsString(mode + " · 2,00"))).check(matches(isDisplayed()));
                var instrumentation = InstrumentationRegistry.getInstrumentation();
                instrumentation.runOnMainSync(() -> {
                    var screen = ActivityLifecycleMonitorRegistry.getInstance()
                            .getActivitiesInStage(Stage.RESUMED).iterator().next();
                    var list = (androidx.recyclerview.widget.RecyclerView) screen.findViewById(R.id.story_list);
                    assertEquals(count, list.getAdapter().getItemCount());
                    var first = (android.widget.TextView) list.getChildAt(0);
                    assertTrue(first.getText().toString().contains(mode + " · 2,00"));
                });
                if (review) {
                    AuthScreenshot.capture(app, "story-45-history");
                    onView(withText(containsString(mode + " · 2,00"))).perform(click());
                    awaitText(R.id.story_score, "2,00 / 10");
                    tap(R.id.story_review);
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                        var reviewScreen = ActivityLifecycleMonitorRegistry.getInstance()
                                .getActivitiesInStage(Stage.RESUMED).iterator().next();
                        var list = (androidx.recyclerview.widget.RecyclerView) reviewScreen.findViewById(R.id.story_list);
                        var row = list.findViewHolderForAdapterPosition(1);
                        assertNotNull(row);
                        var answer = (android.widget.TextView) row.itemView.findViewById(R.id.story_review_text);
                        assertTrue(answer.getText().toString().contains("Đáp án: habit"));
                    });
                    pressBack();
                    pressBack();
                }
            }
            pressBack();
        }
    }

    private void tapFirstSave() {
        for (int attempt = 0; attempt < 40; attempt++) {
            var clicked = new java.util.concurrent.atomic.AtomicBoolean();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                var activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
                var list = (androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.story_list);
                if (list == null) return;
                for (int i = 0; i < list.getChildCount(); i++) {
                    var button = list.getChildAt(i).findViewById(R.id.story_save_word);
                    if (button != null && button.getVisibility() == android.view.View.VISIBLE && button.isEnabled()) {
                        clicked.set(button.performClick());
                        return;
                    }
                }
            });
            if (clicked.get()) {
                for (int wait = 0; wait < 40; wait++) {
                    try {
                        onView(withText(R.string.story_saved_word)).check(matches(isDisplayed()));
                        return;
                    } catch (androidx.test.espresso.NoMatchingViewException | AssertionError retry) {
                        SystemClock.sleep(150);
                    }
                }
                fail("The word was not saved");
            }
            SystemClock.sleep(150);
        }
        fail("No save button for an incorrect word");
    }

    @Test public void revokedSessionResumesPendingStoryOnlyForItsOwner() throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("draftReauth")));
        var auth = app.getAuthRepository();
        String email = "draft-owner-" + UUID.randomUUID() + "@example.test";
        String other = "draft-other-" + UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        this.<Void>auth(cb -> auth.register("Chủ bài nháp", email, password, cb));
        this.<Void>auth(cb -> auth.register("Tài khoản khác", other, password, cb));
        this.<UserProfile>auth(cb -> auth.login(email, password, cb));
        long owner = app.currentUserId();
        app.authRequired = true;
        try {
            try (var screen = topic(1)) {
                awaitText(R.id.detail_count, null);
                screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.open_stories).performClick()));
                awaitText(R.id.story_heading, "Ten Minutes a Day");
                openMode("Thử mức Khó");
                awaitText(R.id.story_progress, "Ô 1/5");
                onView(withId(R.id.story_answer)).perform(scrollTo(), replaceText("goal"), closeSoftKeyboard());
                recreateExercise();
                awaitText(R.id.story_answer, "goal");
                tap(R.id.story_check);
                stu.edu.vn.improveyoureng.data.remote.RemoteLearningRepositoryTest.revoke(
                        app.testSessionStore().read().accessToken);
                onView(withText(R.string.story_submit)).perform(click());
                awaitText(R.id.auth_message, app.getString(R.string.auth_session_expired));
                assertFalse(auth.hasSession());
                loginForm(email, password);
                awaitText(R.id.story_resend, "Gửi lại");
                assertEquals(owner, app.currentUserId());
                var draft = new stu.edu.vn.improveyoureng.data.local.StoryDraftStore(app.getNoBackupFilesDir(),
                        BuildConfig.API_BASE_URL, owner, 1, 1, Story.Mode.HARD);
                var pending = draft.read().getJSONObject("pending");
                assertEquals("goal", pending.getJSONArray("answers").getJSONObject(0).getString("text"));
                tap(R.id.story_resend);
                awaitText(R.id.story_score, "2,00 / 10");
                var saved = new AtomicReference<java.util.List<Story.HistoryItem>>();
                this.<java.util.List<Story.HistoryItem>>auth(cb -> app.getStoryRepository().history(
                        new AuthRepository.Callback<java.util.List<Story.HistoryItem>>() {
                            @Override public void onSuccess(java.util.List<Story.HistoryItem> value) {
                                saved.set(value);
                                cb.onSuccess(value);
                            }
                            @Override public void onError(ApiError error) { cb.onError(error); }
                        }));
                assertEquals(1, saved.get().size());
                assertEquals(pending.getString("attemptId"), saved.get().get(0).attemptId.toString());
            }

            // A second invalidation must not open the original owner's destination for another user.
            try (var screen = ActivityScenario.launch(new android.content.Intent(app, StoryExerciseActivity.class)
                    .putExtra("owner", owner).putExtra("topic", 1L).putExtra("story", 1L)
                    .putExtra("mode", "HARD"))) {
                awaitText(R.id.story_resend, null);
                stu.edu.vn.improveyoureng.data.remote.RemoteLearningRepositoryTest.revoke(
                        app.testSessionStore().read().accessToken);
                recreateExercise();
                awaitText(R.id.auth_message, app.getString(R.string.auth_session_expired));
                loginForm(other, password);
                awaitText(R.id.main_navigation, null);
                assertNotEquals(owner, app.currentUserId());
                try (var otherScreen = ActivityScenario.launch(new android.content.Intent(app, StoryExerciseActivity.class)
                        .putExtra("owner", app.currentUserId()).putExtra("topic", 1L).putExtra("story", 1L)
                        .putExtra("mode", "HARD"))) {
                    awaitText(R.id.story_progress, "Ô 1/5");
                    awaitText(R.id.story_answer, "");
                }
            }
        } finally {
            app.authRequired = false;
            this.<String>auth(auth::logout);
        }
    }

    private void loginForm(String email, String password) {
        onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(email), closeSoftKeyboard());
        onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password), closeSoftKeyboard());
        tap(R.id.auth_submit);
    }

    private void openMode(String mode) {
        tap(R.id.story_choose_mode);
        onView(withText(mode)).perform(click());
    }

    private void tap(int id) {
        onView(withId(id)).perform(scrollTo(), click());
    }

    private void awaitText(int id, String expected) {
        for (int attempt = 0; attempt < 100; attempt++) {
            try {
                onView(withId(id)).check(matches(expected == null
                        ? withEffectiveVisibility(Visibility.VISIBLE)
                        : allOf(withEffectiveVisibility(Visibility.VISIBLE), withText(expected))));
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException retry) {
                SystemClock.sleep(150);
            }
        }
        fail("Missing story view " + id + " with " + expected);
    }

    private void recreateExercise() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED).iterator().next().recreate());
        instrumentation.waitForIdleSync();
    }

    private ActivityScenario<TopicDetailActivity> topic(long id) {
        return ActivityScenario.launch(TopicDetailActivity.intent(app, new Topic(id, "Chủ đề kiểm thử", null, 6)));
    }

    private void login() throws Exception {
        var auth = app.getAuthRepository();
        String email = "story43-" + UUID.randomUUID() + "@example.test";
        String password = "test-story-43-password";
        this.<Void>auth(callback -> auth.register("Học viên kiểm thử", email, password, callback));
        this.<UserProfile>auth(callback -> auth.login(email, password, callback));
    }

    private <T> T auth(Consumer<AuthRepository.Callback<T>> request) throws Exception {
        var done = new CountDownLatch(1);
        var error = new AtomicReference<ApiError>();
        var value = new AtomicReference<T>();
        request.accept(new AuthRepository.Callback<T>() {
            @Override public void onSuccess(T result) { value.set(result); done.countDown(); }
            @Override public void onError(ApiError failure) { error.set(failure); done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        assertNull(error.get() == null ? "" : error.get().code, error.get());
        return value.get();
    }
}
