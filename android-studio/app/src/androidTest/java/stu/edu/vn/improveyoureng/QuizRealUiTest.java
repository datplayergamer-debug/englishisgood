package stu.edu.vn.improveyoureng;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.local.QuizDraftStore;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.AuthSession;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.data.model.QuizResult;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.QuizRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import stu.edu.vn.improveyoureng.ui.home.TopicDetailActivity;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;
import stu.edu.vn.improveyoureng.ui.quiz.QuizActivity;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

public final class QuizRealUiTest {
    private static final String PASSWORD = "quiz-33-instrumentation-test";
    private static final String TITLE = "Ôn từ vựng · kiểm thử 3.3";
    private static final List<Integer> OPTIONS = List.of(
            R.id.quiz_option_a, R.id.quiz_option_b, R.id.quiz_option_c, R.id.quiz_option_d);
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final TestTopicApplication app = (TestTopicApplication) context.getApplicationContext();

    @Test public void opensRandomQuizDirectlyAndResumesTheSelectedDraft() throws Exception {
        var first = new Quiz.Summary(11, 1, "Ôn từ vựng · Đề 1", 1);
        var second = new Quiz.Summary(12, 1, "Ôn từ vựng · Đề 2", 1);
        var selected = new AtomicReference<Quiz.Summary>();
        var selectedKey = new AtomicReference<String>();
        var submitted = new AtomicReference<QuizDraft>();
        var listed = new java.util.concurrent.atomic.AtomicInteger();
        app.dailyTestOwner = 101;
        app.quizTestDraftStore = new QuizDraftStore(context.getCacheDir(), UUID.randomUUID().toString(), app::currentUserId);
        app.quizTestRepository = new QuizRepository() {
            @Override public TopicRepository.Request list(long topicId, TopicRepository.Callback<Quiz.Summary> callback) {
                if (topicId == 1) {
                    assertEquals("The quiz should stay selected when the screen is reopened", 1, listed.incrementAndGet());
                    callback.onSuccess(List.of(first, second));
                } else callback.onSuccess(List.of());
                return () -> {};
            }

            @Override public TopicRepository.Request detail(long topicId, long quizId, AuthRepository.Callback<Quiz> callback) {
                assertEquals(1, topicId);
                assertTrue(quizId == first.id || quizId == second.id);
                Quiz.Summary summary = quizId == first.id ? first : second;
                selected.compareAndSet(null, summary);
                assertSame(selected.get(), summary);
                callback.onSuccess(new Quiz(summary, List.of(new Quiz.Question(summary.id, "Câu hỏi của " + summary.title,
                        List.of("Đáp án A", "Đáp án B", "Đáp án C", "Đáp án D")))));
                return () -> {};
            }

            @Override public TopicRepository.Request submit(long owner, QuizDraft draft, AuthRepository.Callback<Void> callback) {
                assertEquals(selected.get().id, draft.quiz.questions.get(0).id);
                assertEquals(selectedKey.get(), draft.selections.get(0));
                submitted.set(draft);
                callback.onSuccess(null);
                return () -> {};
            }

            @Override public TopicRepository.Request history(AuthRepository.Callback<List<QuizResult.Summary>> callback) {
                throw new AssertionError("Unexpected quiz history request");
            }

            @Override public TopicRepository.Request attempt(UUID id, AuthRepository.Callback<QuizResult> callback) {
                callback.onError(new ApiError("TEST", "No result fixture"));
                return () -> {};
            }
        };
        try {
            try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
                tap(R.id.open_quizzes);
                awaitText(R.id.quiz_start, R.string.quiz_start);
                awaitText(R.id.quiz_intro_title, selected.get().title);
                AuthScreenshot.capture(app, "quiz-direct-intro");
                try {
                    foreground(activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
                    awaitOrientation(Configuration.ORIENTATION_LANDSCAPE);
                    awaitText(R.id.quiz_intro_title, selected.get().title);
                    onView(withId(R.id.main)).perform(swipeUp());
                    onView(withId(R.id.quiz_start)).check(matches(isCompletelyDisplayed()));
                    AuthScreenshot.capture(app, "quiz-direct-landscape");
                } finally {
                    foreground(activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
                    awaitOrientation(Configuration.ORIENTATION_PORTRAIT);
                }
                awaitText(R.id.quiz_intro_title, selected.get().title);
                foreground(activity -> assertTrue(activity.findViewById(R.id.quiz_start).performClick()));
                awaitText(R.id.quiz_prompt, "Câu hỏi của " + selected.get().title);
                List<String> optionLabels = OPTIONS.stream().map(FlashcardFlowTest::viewText).collect(Collectors.toList());
                selectedKey.set(optionLabels.get(0).substring(optionLabels.get(0).length() - 1));
                selectWithKeyboard();
                onView(withId(R.id.quiz_option_a)).check(matches(isChecked()));
                awaitText(R.id.quiz_save_status, R.string.quiz_draft_saved);
                pressBack();
                pressBack();
                tap(R.id.open_quizzes);
                awaitText(R.id.quiz_start, R.string.quiz_resume);
                awaitText(R.id.quiz_intro_title, selected.get().title);
                tap(R.id.quiz_start);
                awaitText(R.id.quiz_prompt, "Câu hỏi của " + selected.get().title);
                assertEquals(optionLabels, OPTIONS.stream().map(FlashcardFlowTest::viewText).collect(Collectors.toList()));
                onView(withId(R.id.quiz_option_a)).check(matches(isChecked()));
                tap(R.id.quiz_check);
                onView(withText(R.string.quiz_submit)).perform(click());
                awaitText(R.id.quiz_heading, R.string.quiz_result_heading);
                assertNotNull(submitted.get());
                pressBack();
                awaitText(R.id.quiz_submit_status, R.string.quiz_submitted);
                tap(R.id.quiz_restart);
                awaitText(R.id.quiz_prompt, "Câu hỏi của " + selected.get().title);
                onView(withId(R.id.quiz_option_a)).check(matches(isNotChecked()));
                awaitText(R.id.quiz_answered, "Đã trả lời 0/1 câu");
                pressBack();
                pressBack();
                assertEquals(1, listed.get());
            }
            try (ActivityScenario<TopicDetailActivity> ignored = topic(2)) {
                tap(R.id.open_quizzes);
                awaitText(R.id.quiz_empty, R.string.quiz_empty);
                onView(withId(R.id.quiz_start)).check(matches(withEffectiveVisibility(Visibility.GONE)));
                pressBack();
                onView(withId(R.id.detail_name)).check(matches(withText("Công nghệ")));
            }
        } finally {
            app.quizTestRepository = null;
            app.quizTestDraftStore = null;
            app.dailyTestOwner = 0;
        }
    }

    @Test public void playAndRestoreQuizUsingTheRealBackend() throws Exception {
        String phase = argument("quizPhase");
        Assume.assumeTrue("save".equals(phase) || "restore".equals(phase));
        String run = argument("quizRun");
        assertTrue(run.matches("[a-f0-9]{12}"));
        app.authRequired = true;
        try {
            if ("save".equals(phase)) {
                login(run, "a");
                try (ActivityScenario<TopicDetailActivity> ignored = topic(2)) {
                    tap(R.id.open_quizzes);
                    awaitText(R.id.quiz_empty, R.string.quiz_empty);
                    pressBack();
                }
                playOffline();
            } else {
                assertTrue(app.currentUserId() > 0);
                restoreOffline();
                login(run, "b");
                try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
                    openQuiz();
                    awaitText(R.id.quiz_start, R.string.quiz_start);
                    tap(R.id.quiz_start);
                    awaitText(R.id.quiz_position, "Câu 1 / 3");
                    onView(withId(R.id.quiz_option_a)).check(matches(isNotChecked()));
                    onView(withId(R.id.quiz_answered)).check(matches(withText("Đã trả lời 0/3 câu")));
                    selectWithKeyboard();
                    onView(withId(R.id.quiz_option_a)).check(matches(isChecked()));
                }
            }
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void requiresNetworkToLogInAfterSavedSessionExpires() throws Exception {
        String phase = argument("authOfflinePhase");
        Assume.assumeTrue("verifyExpired".equals(phase));
        app.authRequired = true;
        try {
            awaitDeviceNetwork(false);
            waitForBackend(true);
            var auth = new TestTopicApplication.TrackingAuth(app.getAuthRepository());
            app.authRepository = auth;
            IdlingRegistry.getInstance().register(auth.idle);
            try (ActivityScenario<AuthActivity> ignored = ActivityScenario.launch(AuthActivity.class)) {
                awaitText(R.id.auth_message, R.string.auth_session_expired);
                assertFalse(auth.hasSession());
                fillLogin(R.id.auth_email, "quiz33-" + argument("quizRun") + "-a@example.test");
                fillLogin(R.id.auth_password, PASSWORD);
                tap(R.id.auth_submit);
                awaitText(R.id.auth_message, "Cần kết nối mạng để đăng nhập. Hãy bật Wi-Fi hoặc dữ liệu di động rồi thử lại.");
                assertFalse(auth.hasSession());
                Log.i("Quiz34", "READY_LOGIN_RECONNECT");
                awaitDeviceNetwork(true);
                tap(R.id.auth_submit);
                onView(withId(R.id.nav_profile)).check(matches(isDisplayed()));
                assertTrue(auth.hasSession());
            } finally {
                IdlingRegistry.getInstance().unregister(auth.idle);
                app.authRepository = null;
            }
        } finally {
            app.authRequired = false;
        }
    }

    private void fillLogin(int id, String value) {
        onView(withId(id)).perform(scrollTo(), replaceText(value), closeSoftKeyboard());
    }

    @Test public void submitsOnceAfterOfflineAndLostResponse() throws Exception {
        String phase = argument("quizSubmit");
        Assume.assumeTrue("queue".equals(phase) || "send".equals(phase) || "receipt".equals(phase));
        String run = argument("quizRun");
        assertTrue(run.matches("[a-f0-9]{12}"));
        app.authRequired = true;
        try {
            if ("queue".equals(phase)) login(run, "a");
            else assertTrue(app.currentUserId() > 0);
            if ("send".equals(phase)) {
                if ("true".equals(argument("quizDeviceOffline"))) {
                    awaitDeviceNetwork(false);
                    waitForBackend(true);
                } else {
                    waitForBackend(false);
                }
                var auth = new TestTopicApplication.TrackingAuth(app.getAuthRepository());
                app.authRepository = auth;
                IdlingRegistry.getInstance().register(auth.idle);
                try (ActivityScenario<AuthActivity> ignored = ActivityScenario.launch(AuthActivity.class)) {
                    onView(withId(R.id.nav_profile)).check(matches(isDisplayed()));
                    AuthScreenshot.capture(app, "quiz-34-reopened-offline");
                } finally {
                    IdlingRegistry.getInstance().unregister(auth.idle);
                    app.authRepository = null;
                }
            }
            try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
                openQuiz();
                awaitText(R.id.quiz_start, "queue".equals(phase) ? R.string.quiz_start
                        : "receipt".equals(phase) ? R.string.quiz_restart : R.string.quiz_resume);
                if (!"receipt".equals(phase)) tap(R.id.quiz_start);
                if ("queue".equals(phase)) {
                    awaitText(R.id.quiz_position, "Câu 1 / 3");
                    tap(R.id.quiz_option_a);
                    tap(R.id.quiz_next);
                    tap(R.id.quiz_option_a);
                    tap(R.id.quiz_next);
                    awaitText(R.id.quiz_save_status, R.string.quiz_draft_saved);
                    Log.i("Quiz34", "READY_OFFLINE");
                    if ("true".equals(argument("quizDeviceOffline"))) {
                        awaitDeviceNetwork(false);
                        waitForBackend(true);
                    } else {
                        waitForBackend(false);
                    }
                    foreground(activity -> {
                        activity.findViewById(R.id.quiz_check).performClick();
                        var dialog = (QuizActivity.CheckDialog) ((QuizActivity) activity)
                                .getSupportFragmentManager().getFragments().get(0);
                        TextView message = dialog.requireDialog().findViewById(android.R.id.message);
                        assertEquals(context.getString(R.string.quiz_check_blanks, 1), message.getText().toString());
                        ((AlertDialog) dialog.requireDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                    });
                    awaitText(R.id.quiz_submit_status, R.string.quiz_pending);
                    awaitText(R.id.quiz_submit_error, R.string.quiz_submit_offline);
                    if ("true".equals(argument("quizDeviceOffline"))) {
                        tap(R.id.quiz_resend);
                        awaitText(R.id.quiz_submit_error, R.string.quiz_submit_offline);
                    }
                    onView(withId(R.id.quiz_play_content)).check(matches(withEffectiveVisibility(Visibility.GONE)));
                    AuthScreenshot.capture(app, "quiz-34-pending");
                } else if ("send".equals(phase)) {
                    awaitText(R.id.quiz_submit_status, R.string.quiz_pending);
                    Log.i("Quiz34", "READY_RECONNECT");
                    if ("true".equals(argument("quizDeviceOffline"))) awaitDeviceNetwork(true);
                    waitForBackend(true);
                    tap(R.id.quiz_resend);
                    awaitText(R.id.quiz_submit_error, R.string.quiz_submit_offline);
                    awaitText(R.id.quiz_submit_status, R.string.quiz_pending);
                    tap(R.id.quiz_resend);
                    awaitText(R.id.quiz_heading, R.string.quiz_result_heading);
                    pressBack();
                    awaitText(R.id.quiz_submit_status, R.string.quiz_submitted);
                    AuthScreenshot.capture(app, "quiz-34-submitted");
                    if ("true".equals(argument("quizRetake"))) verifyRetake();
                    if ("expire".equals(argument("authOfflinePhase"))) {
                        var store = app.testSessionStore();
                        AuthSession session = store.read();
                        assertNotNull(session);
                        long expiredAt = System.currentTimeMillis() - 1000;
                        store.write(new AuthSession(session.accessToken, expiredAt, session.refreshToken,
                                expiredAt, session.user));
                    }
                }
            }
            if ("receipt".equals(phase)) {
                login(run, "b");
                try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
                    openQuiz();
                    awaitText(R.id.quiz_start, R.string.quiz_start);
                    tap(R.id.quiz_start);
                    awaitText(R.id.quiz_position, "Câu 1 / 3");
                    onView(withId(R.id.quiz_answered)).check(matches(withText("Đã trả lời 0/3 câu")));
                }
            }
        } finally {
            app.authRequired = false;
        }
    }

    private void verifyRetake() {
        pressBack();
        pressBack();
        openQuiz();
        awaitText(R.id.quiz_start, R.string.quiz_restart);
        tap(R.id.quiz_start);
        assertFreshQuiz();
        AuthScreenshot.capture(app, "quiz-retake-fresh");
        tap(R.id.quiz_option_b);
        tap(R.id.quiz_next);
        tap(R.id.quiz_next);
        awaitText(R.id.quiz_save_status, R.string.quiz_draft_saved);
        tap(R.id.quiz_check);
        onView(withText(R.string.quiz_submit)).perform(click());
        awaitText(R.id.quiz_heading, R.string.quiz_result_heading);
        pressBack();
        awaitText(R.id.quiz_submit_status, R.string.quiz_submitted);
        tap(R.id.quiz_restart);
        assertFreshQuiz();
    }

    private void assertFreshQuiz() {
        awaitText(R.id.quiz_position, "Câu 1 / 3");
        awaitText(R.id.quiz_answered, "Đã trả lời 0/3 câu");
        onView(withId(R.id.quiz_option_a)).check(matches(isNotChecked()));
        onView(withId(R.id.quiz_option_b)).check(matches(isNotChecked()));
    }

    @Test public void opensResultReviewAndOwnHistory() throws Exception {
        Assume.assumeTrue("true".equals(argument("quizResults")));
        String run = argument("quizRun");
        assertTrue(run.matches("[a-f0-9]{12}"));
        app.authRequired = true;
        try {
            login(run, "a");
            try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
                onView(withId(R.id.nav_profile)).perform(click());
                onView(withId(R.id.open_attempt_history)).perform(click());
                awaitHistoryEmpty();
                pressBack();
            }
            List<Quiz.Question> playedQuestions;
            try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
                openQuiz();
                tap(R.id.quiz_start);
                awaitText(R.id.quiz_position, "Câu 1 / 3");
                playedQuestions = answerFirstTwoFixtureQuestions();
                awaitText(R.id.quiz_save_status, R.string.quiz_draft_saved);
                foreground(activity -> {
                    activity.findViewById(R.id.quiz_check).performClick();
                    var fragment = (QuizActivity.CheckDialog) ((QuizActivity) activity)
                            .getSupportFragmentManager().getFragments().get(0);
                    ((AlertDialog) fragment.requireDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                });

                awaitText(R.id.quiz_heading, R.string.quiz_result_heading);
                awaitText(R.id.error_message, "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại.");
                Log.i("Quiz35", "READY_RESULT_RETRY");
                waitForBackend(true);
                onView(withId(R.id.retry_button)).perform(scrollTo(), click());
                awaitText(R.id.quiz_result_score, "3,33 / 10 điểm");
                awaitText(R.id.quiz_result_correct, "1 / 3 câu đúng");
                AuthScreenshot.capture(app, "quiz-35-result");
                foreground(activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
                awaitOrientation(Configuration.ORIENTATION_LANDSCAPE);
                awaitText(R.id.quiz_result_score, "3,33 / 10 điểm");
                foreground(activity -> {
                    android.view.View review = activity.findViewById(R.id.quiz_review_open);
                    review.requestRectangleOnScreen(new android.graphics.Rect(0, 0, review.getWidth(), review.getHeight()), true);
                    assertTrue(review.getGlobalVisibleRect(new android.graphics.Rect()));
                    assertTrue(review.performClick());
                });
                awaitText(R.id.quiz_heading, R.string.quiz_review_heading);
                foreground(activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
                awaitOrientation(Configuration.ORIENTATION_PORTRAIT);
                assertFixtureReview(playedQuestions);
                AuthScreenshot.capture(app, "quiz-35-review");
                pressBack();
                pressBack();
                awaitText(R.id.quiz_submit_status, R.string.quiz_submitted);
                onView(withId(R.id.quiz_result_open)).perform(scrollTo(), click());
                awaitText(R.id.quiz_result_score, "3,33 / 10 điểm");
                pressBack();
                pressBack();
                pressBack();
            }
            try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
                onView(withId(R.id.nav_profile)).perform(click());
                onView(withId(R.id.open_attempt_history)).perform(click());
                awaitText(R.id.quiz_row_title, TITLE);
                AuthScreenshot.capture(app, "quiz-35-history");
                onView(withText(TITLE)).perform(click());
                assertFixtureReview(playedQuestions);
                pressBack();
                pressBack();
            }
            login(run, "b");
            try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
                onView(withId(R.id.nav_profile)).perform(click());
                onView(withId(R.id.open_attempt_history)).perform(click());
                awaitHistoryEmpty();
                pressBack();
            }
        } finally {
            app.authRequired = false;
        }
    }

    private List<Quiz.Question> answerFirstTwoFixtureQuestions() throws InterruptedException {
        AtomicReference<QuizDraft> loaded = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        app.getQuizDraftStore().findUnfinished(app.currentUserId(), 1, new AuthRepository.Callback<QuizDraft>() {
            @Override public void onSuccess(QuizDraft value) {
                loaded.set(value);
                finished.countDown();
            }
            @Override public void onError(ApiError error) { finished.countDown(); }
        });
        assertTrue("Timed out loading the quiz draft", finished.await(10, TimeUnit.SECONDS));
        assertNotNull("Quiz draft is missing", loaded.get());
        List<Quiz.Question> questions = loaded.get().quiz.questions;
        long lastFixtureId = questions.stream().max(Comparator.comparingLong(question -> question.id)).get().id;
        for (int position = 0; position < questions.size(); position++) {
            Quiz.Question question = questions.get(position);
            if (question.id != lastFixtureId) tap(OPTIONS.get(question.optionOrder.indexOf('A')));
            if (position + 1 < questions.size()) tap(R.id.quiz_next);
        }
        return questions;
    }

    private void assertFixtureReview(List<Quiz.Question> playedQuestions) {
        awaitReviewRows();
        List<Quiz.Question> original = playedQuestions.stream().sorted(Comparator.comparingLong(q -> q.id))
                .collect(Collectors.toList());
        int[] outcomes = {R.string.quiz_review_correct, R.string.quiz_review_wrong, R.string.quiz_review_blank};
        for (int position = 0; position < playedQuestions.size(); position++) {
            Quiz.Question question = playedQuestions.get(position);
            int row = position;
            foreground(activity -> ((RecyclerView) activity.findViewById(R.id.quiz_review_list)).scrollToPosition(row));
            String status = context.getString(R.string.quiz_review_status, row + 1,
                    context.getString(outcomes[original.indexOf(question)]));
            onView(withText(status)).check(matches(isDisplayed()));
        }
    }

    private void awaitHistoryEmpty() {
        for (int attempt = 0; attempt < 50; attempt++) {
            try {
                onView(withId(R.id.attempt_empty)).check(matches(isDisplayed()));
                return;
            } catch (AssertionError error) {
                if (attempt == 49) throw error;
                SystemClock.sleep(100);
            }
        }
    }

    private void awaitReviewRows() {
        for (int attempt = 0; attempt < 50; attempt++) {
            AtomicReference<Integer> count = new AtomicReference<>(0);
            foreground(activity -> {
                RecyclerView review = activity.findViewById(R.id.quiz_review_list);
                if (review != null) count.set(review.getAdapter().getItemCount());
            });
            if (count.get() == 3) return;
            SystemClock.sleep(100);
        }
        fail("Quiz review did not load");
    }

    private void playOffline() throws Exception {
        try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
            openQuiz();
            awaitText(R.id.quiz_count, "3 câu hỏi · 4 lựa chọn mỗi câu");
            AuthScreenshot.capture(app, "quiz-intro");
            tap(R.id.quiz_start);
            awaitText(R.id.quiz_position, "Câu 1 / 3");
            String prompt = FlashcardFlowTest.viewText(R.id.quiz_prompt);
            String lastOption = FlashcardFlowTest.viewText(R.id.quiz_option_d);
            tap(R.id.quiz_option_a);
            onView(withId(R.id.quiz_option_a)).check(matches(isChecked()));
            foreground(activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
            awaitOrientation(Configuration.ORIENTATION_LANDSCAPE);
            awaitText(R.id.quiz_position, "Câu 1 / 3");
            onView(withId(R.id.quiz_prompt)).check(matches(withText(prompt)));
            onView(withId(R.id.quiz_option_d)).check(matches(withText(lastOption)));
            onView(withId(R.id.quiz_option_a)).check(matches(isChecked()));
            AuthScreenshot.capture(app, "quiz-landscape");
            foreground(activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
            awaitOrientation(Configuration.ORIENTATION_PORTRAIT);
            awaitText(R.id.quiz_position, "Câu 1 / 3");

            Log.i("Quiz33", "READY_OFFLINE");
            waitForBackend(false);
            tap(R.id.quiz_next);
            awaitText(R.id.quiz_position, "Câu 2 / 3");
            tap(R.id.quiz_option_c);
            tap(R.id.quiz_previous);
            onView(withId(R.id.quiz_option_a)).check(matches(isChecked()));
            tap(R.id.quiz_next);
            onView(withId(R.id.quiz_option_c)).check(matches(isChecked()));
            tap(R.id.quiz_next);
            awaitText(R.id.quiz_save_status, R.string.quiz_draft_saved);
            foreground(activity -> {
                activity.findViewById(R.id.quiz_check).performClick();
                activity.findViewById(R.id.quiz_check).performClick();
                var dialogs = ((QuizActivity) activity).getSupportFragmentManager().getFragments();
                assertEquals(1, dialogs.size());
                var fragment = (QuizActivity.CheckDialog) dialogs.get(0);
                AlertDialog dialog = (AlertDialog) fragment.requireDialog();
                assertTrue(dialog.isShowing());
                TextView message = dialog.findViewById(android.R.id.message);
                assertEquals(context.getString(R.string.quiz_check_blanks, 1), message.getText().toString());
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            });
            onView(withId(R.id.quiz_position)).check(matches(withText("Câu 3 / 3")));
            onView(withId(R.id.quiz_option_a)).check(matches(isNotChecked()));
            AuthScreenshot.capture(app, "quiz-offline-play");
            foreground(activity -> {
                activity.findViewById(R.id.quiz_check).performClick();
                var fragment = (QuizActivity.CheckDialog) ((QuizActivity) activity)
                        .getSupportFragmentManager().getFragments().get(0);
                ((AlertDialog) fragment.requireDialog()).getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            });
            awaitText(R.id.quiz_start, R.string.quiz_resume);
            pressBack();
            pressBack();
        }
    }

    private void restoreOffline() throws Exception {
        try (ActivityScenario<TopicDetailActivity> ignored = topic(1)) {
            openQuiz();
            awaitText(R.id.quiz_start, R.string.quiz_resume);
            AuthScreenshot.capture(app, "quiz-offline-draft");
            tap(R.id.quiz_start);
            awaitText(R.id.quiz_position, "Câu 3 / 3");
            onView(withId(R.id.quiz_answered)).check(matches(withText("Đã trả lời 2/3 câu")));
            tap(R.id.quiz_previous);
            onView(withId(R.id.quiz_option_c)).check(matches(isChecked()));
            tap(R.id.quiz_next);
            awaitText(R.id.quiz_save_status, R.string.quiz_draft_saved);
            pressBack();
            pressBack();
            Log.i("Quiz33", "READY_RECONNECT");
            waitForBackend(true);
            openQuiz();
            awaitText(R.id.quiz_start, R.string.quiz_resume);
            onView(withId(R.id.error_state)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            pressBack();
        }
    }

    private void openQuiz() {
        tap(R.id.open_quizzes);
        awaitText(R.id.quiz_intro_title, TITLE);
    }

    private ActivityScenario<TopicDetailActivity> topic(long id) {
        return ActivityScenario.launch(TopicDetailActivity.intent(context,
                new Topic(id, id == 1 ? "Đời sống hằng ngày" : "Công nghệ", null, 6)));
    }

    private void login(String run, String account) throws Exception {
        AuthRepository auth = app.getAuthRepository();
        String email = "quiz33-" + run + "-" + account + "@example.test";
        this.<Void>runAuth(callback -> auth.register("Học viên kiểm thử Quiz", email, PASSWORD, callback));
        this.<UserProfile>runAuth(callback -> auth.login(email, PASSWORD, callback));
    }

    private <T> void runAuth(Consumer<AuthRepository.Callback<T>> work) throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<ApiError> error = new AtomicReference<>();
        work.accept(new AuthRepository.Callback<T>() {
            @Override public void onSuccess(T result) { finished.countDown(); }
            @Override public void onError(ApiError failure) { error.set(failure); finished.countDown(); }
        });
        assertTrue("Auth callback timed out", finished.await(20, TimeUnit.SECONDS));
        assertNull(error.get() == null ? "" : error.get().code, error.get());
    }

    private static void foreground(Consumer<Activity> action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> action.accept(
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next()));
    }

    private void selectWithKeyboard() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        for (int attempt = 0; attempt < 12; attempt++) {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
            instrumentation.waitForIdleSync();
            AtomicReference<Boolean> focused = new AtomicReference<>(false);
            foreground(activity -> focused.set(activity.findViewById(R.id.quiz_option_a).hasFocus()));
            if (focused.get()) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
                return;
            }
        }
        fail("Tab never reached the first answer");
    }

    private void awaitOrientation(int orientation) {
        for (int attempt = 0; attempt < 80; attempt++) {
            if (context.getResources().getConfiguration().orientation == orientation) return;
            SystemClock.sleep(100);
        }
        fail("Orientation did not change");
    }

    private void awaitDeviceNetwork(boolean online) {
        var connectivity = context.getSystemService(ConnectivityManager.class);
        for (int attempt = 0; attempt < 100; attempt++) {
            var network = connectivity.getActiveNetwork();
            var capabilities = network == null ? null : connectivity.getNetworkCapabilities(network);
            boolean connected = capabilities != null
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            if (online == connected) return;
            SystemClock.sleep(100);
        }
        fail("Device network state did not change");
    }

    private static void waitForBackend(boolean reachable) throws Exception {
        for (int attempt = 0; attempt < 45; attempt++) {
            HttpURLConnection connection = (HttpURLConnection) new URL(BuildConfig.API_BASE_URL + "/health").openConnection();
            connection.setConnectTimeout(350);
            connection.setReadTimeout(350);
            connection.setRequestProperty("Connection", "close");
            try {
                if ((connection.getResponseCode() == 200) == reachable) return;
            } catch (IOException error) {
                if (!reachable) return;
            } finally {
                connection.disconnect();
            }
            SystemClock.sleep(200);
        }
        fail("Backend reachability did not change");
    }

    private void awaitText(int id, int text) { awaitText(id, context.getString(text)); }

    private void awaitText(int id, String text) {
        for (int attempt = 0; attempt < 100; attempt++) {
            try {
                onView(withId(id)).check((view, missing) -> {
                    if (missing != null) throw missing;
                    assertTrue("View has not been laid out", view.getWidth() > 0);
                    assertTrue("Unexpected text", withText(text).matches(view));
                });
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException error) {
                if (attempt == 99) throw error;
                SystemClock.sleep(120);
            }
        }
    }

    private void tap(int id) {
        if (id == R.id.open_quizzes) {
            foreground(activity -> ((com.google.android.material.appbar.AppBarLayout)
                    activity.findViewById(R.id.detail_app_bar)).setExpanded(true, false));
            onView(withId(id)).perform(click());
        } else if (id == R.id.retry_button) onView(withId(id)).perform(click());
        else onView(withId(id)).perform(scrollTo(), click());
    }

    private static String argument(String key) {
        return InstrumentationRegistry.getArguments().getString(key, "");
    }
}
