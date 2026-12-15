package stu.edu.vn.improveyoureng;

import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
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
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

public final class ItemShopRealUiTest {
    @Test public void purchasesRetryAndPreserveXpAndWeeklyPoints() throws Exception {
        var app = app();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login("shopBuyer");
            onView(withId(R.id.nav_leaderboard)).perform(click());
            await(allOf(withId(R.id.leaderboard_my_points), withText("250 điểm")));
            openShop();
            awaitText(R.id.item_balance, "Bạn đang có 250 điểm");
            AuthScreenshot.capture(app, "items-store-before");
            var network = app.getSystemService(ConnectivityManager.class);
            try {
                shell("svc wifi disable");
                shell("svc data disable");
                for (int i = 0; i < 30 && network.getActiveNetwork() != null; i++) SystemClock.sleep(200);
                assertNull(network.getActiveNetwork());
                onView(withId(R.id.item_buy)).perform(scrollTo(), click());
                await(allOf(withId(R.id.retry_button), withText("Kiểm tra lại giao dịch")));
                AuthScreenshot.capture(app, "items-offline");
                pressBack();
            } finally {
                shell("svc data enable");
                shell("svc wifi enable");
            }
            for (int i = 0; i < 50 && network.getActiveNetwork() == null; i++) SystemClock.sleep(200);
            assertNotNull(network.getActiveNetwork());
            onView(withId(R.id.profile_item_shop)).perform(scrollTo(), click());
            awaitText(R.id.item_buy, "Kiểm tra lại giao dịch");
            onView(withId(R.id.item_buy)).perform(scrollTo(), click());
            awaitText(R.id.item_balance, "Bạn đang có 150 điểm");
            awaitText(R.id.item_quantity, "Đang giữ 1/2 thẻ");
            onView(withId(R.id.item_buy)).perform(scrollTo(), click());
            awaitText(R.id.item_balance, "Bạn đang có 50 điểm");
            awaitText(R.id.item_quantity, "Đang giữ 2/2 thẻ");
            onView(withId(R.id.item_buy)).check(matches(not(isEnabled())));
            AuthScreenshot.capture(app, "items-store-full");
            onView(withId(R.id.item_inventory)).perform(scrollTo(), click());
            awaitText(R.id.item_quantity, "Đang giữ 2/2 thẻ");
            AuthScreenshot.capture(app, "items-inventory");
            pressBack();
            onView(withId(R.id.item_history)).perform(scrollTo(), click());
            await(withText(containsString("+250 điểm")));
            onView(withId(R.id.daily_content)).check((view, error) -> {
                if (error != null) throw error;
                var pane = (android.widget.LinearLayout) view;
                int charges = 0;
                for (int i = 0; i < pane.getChildCount(); i++) {
                    if (pane.getChildAt(i) instanceof android.widget.TextView
                            && ((android.widget.TextView) pane.getChildAt(i)).getText().toString()
                            .contains("Đổi thẻ đóng băng Streak · -100 điểm")) charges++;
                }
                assertEquals(2, charges);
            });
            AuthScreenshot.capture(app, "items-history");
            pressBack();
            pressBack();
            onView(withId(R.id.nav_leaderboard)).perform(click());
            awaitText(R.id.leaderboard_my_points, "250 điểm");
            AuthScreenshot.capture(app, "items-weekly");
            onView(withId(R.id.nav_learn)).perform(click());
            onView(withId(R.id.home_daily)).perform(click());
            await(withId(R.id.daily_level_open));
            onView(withId(R.id.daily_level_open)).perform(scrollTo(), click());
            awaitText(R.id.level_xp, "250 XP đã kiếm");
            AuthScreenshot.capture(app, "items-level");
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void compactInventoryShowsConsumedCardAndRulesOpenByKeyboard() throws Exception {
        var app = app();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login("shopFreeze");
            openShop();
            awaitText(R.id.item_balance, "Bạn đang có 0 điểm");
            awaitText(R.id.item_feedback, "Bạn cần thêm 100 điểm để đổi thẻ.");
            onView(withId(R.id.item_buy)).check(matches(not(isEnabled())));
            onView(withId(R.id.item_scroll)).perform(swipeUp(), swipeUp());
            AuthScreenshot.capture(app, "items-shop-compact-scrolled");
            onView(withId(R.id.item_inventory)).perform(click());
            await(withId(R.id.item_rules));
            awaitText(R.id.item_quantity, "Đang giữ 0/2 thẻ");
            AuthScreenshot.capture(app, "items-inventory-compact");
            onView(withId(R.id.item_rules)).perform(new ViewAction() {
                @Override public Matcher<View> getConstraints() { return isDisplayed(); }
                @Override public String getDescription() { return "focus the freeze rules button"; }
                @Override public void perform(UiController controller, View view) {
                    assertTrue(view.requestFocusFromTouch());
                }
            }).check(matches(hasFocus())).perform(pressKey(KeyEvent.KEYCODE_DPAD_CENTER));
            await(withText(containsString("Mỗi ngày bỏ lỡ dùng một thẻ.")));
            AuthScreenshot.captureDisplay(app, "items-rules-compact");
            pressBack();
            awaitText(R.id.item_quantity, "Đang giữ 0/2 thẻ");
            pressBack();
            awaitText(R.id.item_balance, "Bạn đang có 0 điểm");
        } finally {
            app.authRequired = false;
        }
    }

    private static TestTopicApplication app() {
        return (TestTopicApplication) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
    }

    private static void login(String key) {
        var args = InstrumentationRegistry.getArguments();
        String email = args.getString(key);
        String password = args.getString("shopPassword");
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
