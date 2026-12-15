package stu.edu.vn.improveyoureng;

import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.ScrollView;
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
import static org.hamcrest.Matchers.is;

public final class M3AcceptanceUiTest {
    @Test public void earnsPointsInFlashcardsAndSpendsOnlyTheBalance() {
        var app = app();
        var args = arguments();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login(args);
            openDaily();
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
            AuthScreenshot.capture(app, "m3-earned-task");
            level("220 XP đã kiếm");
            pressBack();

            board(args);
            openShop();
            awaitText(R.id.item_balance, "Bạn đang có 220 điểm");
            onView(withId(R.id.item_buy)).perform(scrollTo(), click());
            awaitText(R.id.item_balance, "Bạn đang có 120 điểm");
            awaitText(R.id.item_quantity, "Đang giữ 1/2 thẻ");
            AuthScreenshot.capture(app, "m3-purchased");
            onView(withId(R.id.item_history)).perform(scrollTo(), click());
            await(withText(containsString("Đổi thẻ đóng băng Streak · -100 điểm")));
            AuthScreenshot.capture(app, "m3-point-history");
            pressBack();
            pressBack();
            board(args);
            AuthScreenshot.capture(app, "m3-weekly-after-purchase");
            onView(withId(R.id.nav_learn)).perform(click());
            openDaily();
            level("220 XP đã kiếm");
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void newLoginShowsPreservedPointsStockAndBadge() {
        var app = app();
        var args = arguments();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            login(args);
            board(args);
            AuthScreenshot.capture(app, "m3-weekly-after-reset");
            onView(withId(R.id.nav_learn)).perform(click());
            openDaily();
            awaitText(R.id.daily_completed_streak, "7 ngày");
            AuthScreenshot.capture(app, "m3-streak");
            onView(withId(R.id.main)).perform(new ViewAction() {
                @Override public Matcher<View> getConstraints() { return isAssignableFrom(ScrollView.class); }
                @Override public String getDescription() { return "scroll the completed daily plan to its footer"; }
                @Override public void perform(UiController controller, View view) {
                    ScrollView scroll = (ScrollView) view;
                    scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                    controller.loopMainThreadUntilIdle();
                }
            });
            onView(withId(R.id.daily_level_open)).perform(click());
            awaitText(R.id.level_xp, "252 XP đã kiếm");
            AuthScreenshot.capture(app, "m3-level-after-reset");
            pressBack();
            pressBack();

            openShop();
            awaitText(R.id.item_balance, "Bạn đang có 152 điểm");
            awaitText(R.id.item_quantity, "Đang giữ 0/2 thẻ");
            AuthScreenshot.capture(app, "m3-stock-after-reset");
            onView(withId(R.id.item_badges)).perform(scrollTo(), click());
            awaitText(R.id.badges_summary, "Đã mở khóa 1/4 huy hiệu");
            onView(allOf(withId(R.id.badge_status), isDescendantOfA(withTagValue(is((Object) "STREAK_7")))))
                    .check(matches(withText("Đã đạt")));
            AuthScreenshot.capture(app, "m3-badge-after-reset");
        } finally {
            app.authRequired = false;
        }
    }

    private static Bundle arguments() {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeNotNull(args.getString("m3Email"), args.getString("m3Password"), args.getString("m3Week"));
        return args;
    }

    private static TestTopicApplication app() {
        return (TestTopicApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
    }

    private static void login(Bundle args) {
        await(withId(R.id.auth_login));
        onView(withId(R.id.auth_login)).perform(scrollTo(), click());
        onView(withId(R.id.auth_email)).perform(scrollTo(), replaceText(args.getString("m3Email")));
        onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(args.getString("m3Password")), closeSoftKeyboard());
        onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
        await(withId(R.id.home_daily));
    }

    private static void openDaily() {
        onView(withId(R.id.home_daily)).perform(click());
        await(withId(R.id.daily_summary));
    }

    private static void level(String label) {
        onView(withId(R.id.daily_level_open)).perform(scrollTo(), click());
        awaitText(R.id.level_xp, label);
        pressBack();
        await(withId(R.id.daily_summary));
    }

    private static void board(Bundle args) {
        onView(withId(R.id.nav_leaderboard)).perform(click());
        awaitText(R.id.leaderboard_my_points, args.getString("m3Week") + " điểm");
    }

    private static void openShop() {
        onView(withId(R.id.nav_profile)).perform(click());
        onView(withId(R.id.profile_item_shop)).perform(scrollTo(), click());
        await(withId(R.id.item_balance));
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
