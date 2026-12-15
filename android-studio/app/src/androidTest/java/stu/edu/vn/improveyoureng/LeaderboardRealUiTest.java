package stu.edu.vn.improveyoureng;

import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.hamcrest.Matcher;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.*;

public final class LeaderboardRealUiTest {
    @Test public void learningUpdatesWeeklyStandingAndTheOtherAccountSeesItsOwnRank() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        String first = args.getString("rankFirst");
        String second = args.getString("rankSecond");
        String password = args.getString("rankPassword");
        Assume.assumeNotNull(first, second, password);
        var app = app();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login(first, password);
            onView(withId(R.id.nav_leaderboard)).perform(click());
            await(withId(R.id.leaderboard_empty));
            await(allOf(withId(R.id.leaderboard_my_rank), withText("Chưa xếp hạng")));
            await(allOf(withId(R.id.leaderboard_my_points), withText("0 điểm")));
            AuthScreenshot.capture(app, "rank-empty");

            onView(withId(R.id.leaderboard_rules_icon)).perform(click());
            await(withId(R.id.leaderboard_open_daily));
            AuthScreenshot.capture(app, "rank-rules");
            onView(withId(R.id.leaderboard_open_daily)).perform(scrollTo(), click());
            await(withId(R.id.daily_summary));
            onView(allOf(withText("Đời sống hằng ngày"), isDescendantOfA(withId(R.id.daily_task_list))))
                    .perform(scrollTo(), click());
            await(allOf(withId(R.id.flashcard_start), isEnabled()));
            onView(withId(R.id.flashcard_start)).perform(click());
            await(withId(R.id.flashcard_word));
            for (int i = 0; i < 6; i++) onView(withId(R.id.flashcard_next)).perform(scrollTo(), click());
            await(withId(R.id.flashcard_result_count));
            pressBack();
            pressBack();
            await(allOf(withId(R.id.daily_summary), withText(containsString("10 điểm"))));
            onView(withId(R.id.daily_level_open)).perform(scrollTo(), click());
            await(allOf(withId(R.id.level_xp), withText("10 XP đã kiếm")));
            AuthScreenshot.capture(app, "rank-level-regression");
            pressBack();
            pressBack();
            onView(withId(R.id.leaderboard_rules_back)).perform(click());
            await(allOf(withId(R.id.leaderboard_my_points), withText("10 điểm")));
            await(allOf(withId(R.id.leaderboard_my_rank), withText("Hạng 1")));
            AuthScreenshot.capture(app, "rank-first");

            onView(withId(R.id.nav_profile)).perform(click());
            onView(withId(R.id.logout_button)).perform(scrollTo(), click());
            login(second, password);
            onView(withId(R.id.nav_leaderboard)).perform(click());
            await(allOf(withId(R.id.leaderboard_my_rank), withText("Chưa xếp hạng")));
            await(allOf(withId(R.id.leaderboard_my_points), withText("0 điểm")));
            await(allOf(withId(R.id.leaderboard_name), withText("Học viên Mẫu A"),
                    isDescendantOfA(withId(R.id.leaderboard_rows))));
            AuthScreenshot.capture(app, "rank-second");

            onView(withId(R.id.nav_learn)).perform(click());
            var network = app.getSystemService(ConnectivityManager.class);
            try {
                shell("svc wifi disable");
                shell("svc data disable");
                for (int i = 0; i < 30 && network.getActiveNetwork() != null; i++) SystemClock.sleep(200);
                assertNull(network.getActiveNetwork());
                onView(withId(R.id.nav_leaderboard)).perform(click());
                await(withId(R.id.leaderboard_error));
                AuthScreenshot.capture(app, "rank-offline");
            } finally {
                shell("svc data enable");
                shell("svc wifi enable");
            }
            for (int i = 0; i < 50 && network.getActiveNetwork() == null; i++) SystemClock.sleep(200);
            assertNotNull(network.getActiveNetwork());
            onView(allOf(withId(R.id.retry_button), isDescendantOfA(withId(R.id.leaderboard_error))))
                    .perform(scrollTo(), click());
            await(allOf(withId(R.id.leaderboard_my_points), withText("0 điểm")));
            await(allOf(withId(R.id.leaderboard_name), withText("Học viên Mẫu A"),
                    isDescendantOfA(withId(R.id.leaderboard_rows))));
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void compactBoardAndRulesCanBeUsedWithKeyboardAndBack() {
        var args = InstrumentationRegistry.getArguments();
        String email = args.getString("rankSecond");
        String password = args.getString("rankPassword");
        Assume.assumeNotNull(email, password);
        var app = app();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login(email, password);
            onView(withId(R.id.nav_leaderboard)).perform(click());
            await(withId(R.id.leaderboard_my_points));
            AuthScreenshot.capture(app, "rank-compact");
            onView(withId(R.id.leaderboard_scroll)).perform(swipeUp());
            onView(withId(R.id.leaderboard_my_points)).check(matches(isDisplayed()));
            onView(withId(R.id.leaderboard_scroll)).perform(swipeDown());
            onView(withId(R.id.leaderboard_rules_icon)).perform(new ViewAction() {
                @Override public Matcher<View> getConstraints() { return isDisplayed(); }
                @Override public String getDescription() { return "focus the rules button"; }
                @Override public void perform(UiController controller, View view) {
                    assertTrue(view.requestFocusFromTouch());
                }
            }).check(matches(hasFocus())).perform(pressKey(KeyEvent.KEYCODE_DPAD_CENTER));
            await(withId(R.id.leaderboard_rules_back));
            onView(withId(R.id.leaderboard_rules_scroll)).perform(swipeUp(), swipeUp());
            onView(withId(R.id.leaderboard_open_daily)).check(matches(isDisplayed()));
            AuthScreenshot.capture(app, "rank-rules-compact-scrolled");
            pressBack();
            await(withId(R.id.leaderboard_my_points));
            pressBack();
            await(withId(R.id.home_daily));
        } finally {
            app.authRequired = false;
        }
    }

    private static TestTopicApplication app() {
        return (TestTopicApplication) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
    }

    private static void login(String email, String password) {
        await(withId(R.id.auth_login));
        onView(withId(R.id.auth_login)).perform(scrollTo(), click());
        onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(email));
        onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password), closeSoftKeyboard());
        onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
        await(withId(R.id.home_daily));
    }

    private static void shell(String command) throws Exception {
        try (var parcel = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
             var output = new java.io.FileInputStream(parcel.getFileDescriptor())) {
            while (output.read() != -1) { }
        }
    }

    private static void await(Matcher<View> matcher) {
        for (int i = 0; ; i++) {
            try {
                onView(matcher).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException error) {
                if (i >= 60) throw error;
                SystemClock.sleep(200);
            }
        }
    }
}
