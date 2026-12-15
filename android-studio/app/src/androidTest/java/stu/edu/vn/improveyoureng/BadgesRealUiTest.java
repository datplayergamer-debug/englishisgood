package stu.edu.vn.improveyoureng;

import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.GridLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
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
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.*;

public final class BadgesRealUiTest {
    @Test public void existingAwardIsScopedAndRefreshesAfterRetryAndDailyNavigation() throws Exception {
        var app = app();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login("badgeA");
            openShop();
            onView(withId(R.id.item_badges)).perform(scrollTo(), click());
            awaitText(R.id.badges_summary, "Đã mở khóa 1/4 huy hiệu");
            checkStatus("STREAK_7", "Đã đạt");
            checkStatus("STREAK_30", "Chưa mở khóa");
            checkStatus("DAYS_100", "Chưa mở khóa");
            checkStatus("HARD_PLAN", "Chưa mở khóa");
            AuthScreenshot.capture(app, "badges-earned");
            onView(withId(R.id.badges_continue)).perform(scrollTo(), click());
            await(withId(R.id.daily_summary));
            pressBack();
            awaitText(R.id.badges_summary, "Đã mở khóa 1/4 huy hiệu");
            pressBack();

            var network = app.getSystemService(ConnectivityManager.class);
            try {
                shell("svc wifi disable");
                shell("svc data disable");
                for (int i = 0; i < 30 && network.getActiveNetwork() != null; i++) SystemClock.sleep(200);
                assertNull(network.getActiveNetwork());
                onView(withId(R.id.item_badges)).perform(scrollTo(), click());
                await(withId(R.id.error_state));
                AuthScreenshot.capture(app, "badges-offline");
            } finally {
                shell("svc data enable");
                shell("svc wifi enable");
            }
            for (int i = 0; i < 50 && network.getActiveNetwork() == null; i++) SystemClock.sleep(200);
            assertNotNull(network.getActiveNetwork());
            onView(withId(R.id.retry_button)).perform(scrollTo(), click());
            awaitText(R.id.badges_summary, "Đã mở khóa 1/4 huy hiệu");

            pressBack();
            pressBack();
            onView(withId(R.id.logout_button)).perform(scrollTo(), click());
            login("badgeB");
            openShop();
            onView(withId(R.id.item_badges)).perform(scrollTo(), click());
            awaitText(R.id.badges_summary, "Đã mở khóa 0/4 huy hiệu");
            checkStatus("STREAK_7", "Chưa mở khóa");
            AuthScreenshot.capture(app, "badges-locked");
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void compactBadgeCardsAndDailyButtonWorkWithKeyboard() {
        var app = app();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login("badgeA");
            openShop();
            await(withId(R.id.item_balance));
            onView(withId(R.id.item_scroll)).perform(swipeUp(), swipeUp());
            pressButtonWithKeyboard(R.id.item_badges);
            await(withId(R.id.badges_grid));
            awaitText(R.id.badges_summary, "Đã mở khóa 1/4 huy hiệu");
            onView(withId(R.id.badges_grid)).check((view, error) -> {
                if (error != null) throw error;
                assertEquals(1, ((GridLayout) view).getColumnCount());
            });
            checkStatus("STREAK_7", "Đã đạt");
            AuthScreenshot.capture(app, "badges-compact");
            onView(withId(R.id.badges_scroll)).perform(swipeUp(), swipeUp(), swipeUp());
            AuthScreenshot.capture(app, "badges-compact-end");
            pressButtonWithKeyboard(R.id.badges_continue);
            await(withId(R.id.daily_summary));
            pressBack();
            await(withId(R.id.badges_title));
        } finally {
            app.authRequired = false;
        }
    }

    private static void pressButtonWithKeyboard(int id) {
        onView(withId(id)).perform(new ViewAction() {
            @Override public Matcher<View> getConstraints() { return withEffectiveVisibility(Visibility.VISIBLE); }
            @Override public String getDescription() { return "focus the button"; }
            @Override public void perform(UiController controller, View view) {
                assertTrue(view.requestFocusFromTouch());
                controller.loopMainThreadUntilIdle();
            }
        }).check(matches(hasFocus())).perform(pressKey(KeyEvent.KEYCODE_DPAD_CENTER));
    }

    private static void checkStatus(String code, String label) {
        onView(allOf(withId(R.id.badge_status), isDescendantOfA(withTagValue(is((Object) code)))))
                .check(matches(withText(label)));
    }

    private static TestTopicApplication app() {
        return (TestTopicApplication) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
    }

    private static void login(String key) {
        var args = InstrumentationRegistry.getArguments();
        String email = args.getString(key);
        String password = args.getString("badgePassword");
        Assume.assumeNotNull(email, password);
        await(withId(R.id.auth_login));
        onView(withId(R.id.auth_login)).perform(scrollTo(), click());
        onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(email));
        onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password), closeSoftKeyboard());
        onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
        await(withId(R.id.home_daily));
    }

    private static void openShop() {
        onView(withId(R.id.nav_profile)).perform(click());
        onView(withId(R.id.profile_item_shop)).perform(scrollTo(), click());
    }

    private static void shell(String command) throws Exception {
        try (var parcel = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
             var output = new java.io.FileInputStream(parcel.getFileDescriptor())) {
            while (output.read() != -1) { }
        }
    }

    private static void awaitText(int id, String text) {
        await(allOf(withId(id), withText(text)));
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
