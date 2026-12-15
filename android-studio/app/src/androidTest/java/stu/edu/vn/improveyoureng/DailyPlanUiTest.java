package stu.edu.vn.improveyoureng;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlan;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlanActivity;
import stu.edu.vn.improveyoureng.ui.daily.DailyRepository;
import stu.edu.vn.improveyoureng.ui.daily.MockDailyRepository;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.UiController;
import android.graphics.Rect;
import android.view.View;
import android.widget.ScrollView;
import org.hamcrest.Matcher;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;

public final class DailyPlanUiTest {
    private static final long OWNER = 7401;
    private TestTopicApplication app;

    @Before public void setUp() {
        app = (TestTopicApplication) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        app.dailyTestOwner = OWNER;
    }

    @After public void tearDown() {
        app.dailyTestRepository = null;
        app.dailyTestOwner = 0;
    }

    @Test public void requestsDailyPlanOnEntryAndLeavesHomeUsableOnFailure() {
        var demo = new MockDailyRepository();
        var requestedOwner = new AtomicReference<Long>();
        app.dailyTestRepository = new DailyRepository() {
            @Override public Request today(long owner, Callback<DailyPlan> callback) {
                requestedOwner.set(owner);
                callback.onError(new ApiError("SERVICE_UNAVAILABLE", "Phiếu tạm thời chưa tải được."));
                return () -> {};
            }
            @Override public Request upgrade(long owner, long id, DailyPlan.Difficulty level, Callback<DailyPlan> cb) {
                return demo.upgrade(owner, id, level, cb);
            }
            @Override public Request points(long owner, Callback<List<DailyPlan.Point>> cb) { return demo.points(owner, cb); }
            @Override public Request earnedXp(long owner, Callback<Long> cb) { return demo.earnedXp(owner, cb); }
            @Override public void start(long owner, UUID id) {}
            @Override public void heartbeat(long owner, UUID id, long sequence) {}
        };
        try (var screen = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.home_daily)).check(matches(isDisplayed()));
            org.junit.Assert.assertEquals(Long.valueOf(OWNER), requestedOwner.get());
        }
    }

    @Test public void opensTaskAndUpgradesFromEasyToHard() throws java.io.IOException {
        app.dailyTestRepository = new MockDailyRepository();
        try (var screen = ActivityScenario.launch(DailyPlanActivity.intent(app, OWNER))) {
            onView(withId(R.id.daily_heading)).check(matches(withText(R.string.daily_title)));
            onView(withText("Flashcard 1")).perform(scrollTo(), click());
            onView(withId(R.id.flashcard_topic)).check(matches(withText("Flashcard 1")));
            pressBack();
            onView(withId(R.id.daily_upgrade)).perform(scrollTo(), click());
            onView(withId(R.id.difficulty_confirm)).check(matches(org.hamcrest.Matchers.not(isEnabled())));
            AuthScreenshot.captureDisplay(app, "daily-difficulty");
            onView(withText("Khó")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());
            onView(withId(R.id.difficulty_confirm)).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());
            onView(withId(R.id.daily_summary)).check(matches(withText(containsString("Khó"))));
            onView(withText("Truyện 2 · Khó")).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.daily_upgrade)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            screen.onActivity(current -> ((ScrollView) current.findViewById(R.id.main)).scrollTo(0, 0));
            AuthScreenshot.capture(app, "daily-plan-hard");
        }
    }

    @Test public void showsEmptyHistoryLevelAndRecoveredCompletion() {
        var demo = new MockDailyRepository();
        app.dailyTestRepository = new DailyRepository() {
            boolean fail = true;

            @Override public Request today(long owner, Callback<DailyPlan> callback) {
                if (fail) {
                    fail = false;
                    var task = (Runnable) () -> callback.onError(new ApiError("SERVICE_UNAVAILABLE", "Phiếu tạm thời chưa tải được."));
                    var main = new android.os.Handler(android.os.Looper.getMainLooper());
                    main.post(task);
                    return () -> main.removeCallbacks(task);
                }
                return demo.today(owner, new Callback<DailyPlan>() {
                    @Override public void onSuccess(DailyPlan plan) {
                        callback.onSuccess(new DailyPlan(plan.id, plan.date, plan.difficulty, 600, 600, 1, 35,
                                Instant.now(), java.util.Collections.emptyList()));
                    }
                    @Override public void onError(ApiError error) { callback.onError(error); }
                });
            }

            @Override public Request upgrade(long owner, long id, DailyPlan.Difficulty level, Callback<DailyPlan> cb) {
                return demo.upgrade(owner, id, level, cb);
            }
            @Override public Request points(long owner, Callback<List<DailyPlan.Point>> cb) { return demo.points(owner, cb); }
            @Override public Request earnedXp(long owner, Callback<Long> cb) { return demo.earnedXp(owner, cb); }
            @Override public void start(long owner, UUID id) {}
            @Override public void heartbeat(long owner, UUID id, long sequence) {}
        };
        try (var screen = ActivityScenario.launch(DailyPlanActivity.intent(app, OWNER))) {
            onView(withText("Phiếu tạm thời chưa tải được.")).check(matches(isDisplayed()));
            onView(withId(R.id.retry_button)).perform(scrollTo(), click());
            onView(withId(R.id.daily_heading)).check(matches(withText(R.string.daily_completed)));
            onView(withId(R.id.daily_completed_streak)).perform(scrollTo()).check(matches(withText("1 ngày")));
            onView(withId(R.id.daily_completed_points)).perform(scrollTo())
                    .check(matches(withText("35 điểm đã kiếm hôm nay")));
            screen.onActivity(current -> ((ScrollView) current.findViewById(R.id.main)).scrollTo(0, 0));
            AuthScreenshot.capture(app, "daily-plan-completed");
            onView(withId(R.id.daily_level_open)).perform(scrollTo(), click());
            onView(withText("Cấp 1")).check(matches(isDisplayed()));
            AuthScreenshot.capture(app, "daily-level");
            pressBack();
            onView(withId(R.id.daily_history_open)).perform(scrollTo(), click());
            onView(withText(R.string.daily_no_points)).check(matches(isDisplayed()));
            AuthScreenshot.capture(app, "daily-history-empty");
            pressBack();
            onView(withId(R.id.daily_upgrade)).perform(scrollTo()).check(matches(isEnabled()));
            var activity = new AtomicReference<android.app.Activity>();
            screen.onActivity(activity::set);
            onView(withId(R.id.daily_continue)).perform(scrollTo(), click());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    org.junit.Assert.assertTrue(activity.get().isFinishing()));
        }
    }
    private static ViewAction scrollTo() {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return isDescendantOfA(isAssignableFrom(ScrollView.class)); }
            @Override public String getDescription() { return "scroll target into the padded viewport"; }
            @Override public void perform(UiController ui, View view) {
                var scroll = (ScrollView) view.getRootView().findViewById(R.id.main);
                var bounds = new Rect(0, 0, view.getWidth(), view.getHeight());
                scroll.offsetDescendantRectToMyCoords(view, bounds);
                scroll.scrollTo(0, bounds.top - scroll.getPaddingTop() - 12);
                ui.loopMainThreadUntilIdle();
            }
        };
    }
}
