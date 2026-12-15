package stu.edu.vn.improveyoureng;

import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.allOf;

public final class DailyPlanRealUiTest {
    @Test public void flashcardCompletionAppearsInServerPlanHistoryAndXp() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        String email = InstrumentationRegistry.getArguments().getString("dailyEmail");
        String password = InstrumentationRegistry.getArguments().getString("dailyPassword");
        Assume.assumeNotNull(email, password);
        var app = (TestTopicApplication) instrumentation.getTargetContext().getApplicationContext();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            onView(withId(R.id.auth_login)).perform(click());
            onView(withId(R.id.auth_email)).perform(replaceText(email));
            onView(withId(R.id.auth_password)).perform(replaceText(password), closeSoftKeyboard());
            onView(withId(R.id.auth_submit)).perform(click());
            await(withId(R.id.home_daily));
            onView(withId(R.id.home_daily)).perform(click());
            await(withId(R.id.daily_summary));
            onView(withText("Quiz kiểm thử 7.5")).perform(scrollTo(), click());
            await(allOf(withId(R.id.quiz_intro_title), withText("Quiz kiểm thử 7.5")));
            pressBack();
            onView(withText("Ten Minutes a Day · Dễ")).perform(scrollTo(), click());
            await(allOf(withId(R.id.story_heading), withText("Ten Minutes a Day")));
            onView(withId(R.id.story_choose_mode)).perform(scrollTo(), click());
            await(allOf(withId(R.id.story_bank), withEffectiveVisibility(Visibility.VISIBLE)));
            pressBack();
            pressBack();
            onView(allOf(withText("Đời sống hằng ngày"), isDescendantOfA(withId(R.id.daily_task_list))))
                    .perform(scrollTo(), click());
            await(allOf(withId(R.id.flashcard_start), isEnabled()));
            onView(withId(R.id.flashcard_start)).perform(click());
            await(withId(R.id.flashcard_word));
            onView(withId(R.id.flashcard_flip)).perform(scrollTo(), click());
            SystemClock.sleep(16_500);
            for (int index = 0; index < 6; index++) onView(withId(R.id.flashcard_next)).perform(scrollTo(), click());
            await(withId(R.id.flashcard_result_count));
            pressBack();
            pressBack();
            await(allOf(withId(R.id.daily_summary), withText(containsString("10 điểm"))));
            await(allOf(withId(R.id.daily_time), withText(org.hamcrest.Matchers.not(containsString("0:00")))));
            AuthScreenshot.capture(app, "daily-real-plan");
            onView(withId(R.id.daily_history_open)).perform(scrollTo(), click());
            await(withText(containsString("+10 điểm")));
            AuthScreenshot.capture(app, "daily-real-points");
            pressBack();
            onView(withId(R.id.daily_level_open)).perform(scrollTo(), click());
            await(withText("10 XP đã kiếm"));
            pressBack();
            onView(withId(R.id.daily_upgrade)).perform(scrollTo(), click());
            onView(withText("Trung bình")).perform(click());
            onView(withId(R.id.difficulty_confirm)).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());
            await(allOf(withId(R.id.daily_summary), withText(containsString("Trung bình · 10 điểm"))));
            pressBack();
            try {
                shell("svc wifi disable");
                shell("svc data disable");
                var network = app.getSystemService(android.net.ConnectivityManager.class);
                for (int count = 0; count < 30 && network.getActiveNetwork() != null; count++) SystemClock.sleep(200);
                org.junit.Assert.assertNull(network.getActiveNetwork());
                onView(withId(R.id.home_daily)).perform(click());
                await(withId(R.id.error_message));
            } finally {
                shell("svc data enable");
                shell("svc wifi enable");
            }
            var network = app.getSystemService(android.net.ConnectivityManager.class);
            for (int count = 0; count < 50 && network.getActiveNetwork() == null; count++) SystemClock.sleep(200);
            onView(withId(R.id.retry_button)).perform(scrollTo(), click());
            await(allOf(withId(R.id.daily_summary), withText(containsString("Trung bình · 10 điểm"))));
        } finally {
            app.authRequired = false;
        }
    }

    @Test public void adminConfigurationIsShownInPlanShopAndBadges() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var args = InstrumentationRegistry.getArguments();
        String email = args.getString("settingsEmail");
        String password = args.getString("settingsPassword");
        Assume.assumeNotNull(email, password);
        var app = (TestTopicApplication) instrumentation.getTargetContext().getApplicationContext();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            onView(withId(R.id.auth_login)).perform(click());
            onView(withId(R.id.auth_email)).perform(replaceText(email));
            onView(withId(R.id.auth_password)).perform(replaceText(password), closeSoftKeyboard());
            onView(withId(R.id.auth_submit)).perform(click());
            await(withId(R.id.home_daily));
            onView(withId(R.id.home_daily)).perform(click());
            await(withId(R.id.daily_summary));
            onView(withId(R.id.daily_upgrade)).perform(scrollTo(), click());
            await(allOf(withId(R.id.difficulty_easy_details), withText(containsString("12 phút"))));
            AuthScreenshot.capture(app, "configured-daily-options");
            pressBack();
            pressBack();

            onView(withId(R.id.nav_profile)).perform(click());
            onView(withId(R.id.profile_item_shop)).perform(scrollTo(), click());
            await(allOf(withId(R.id.item_price), withText(containsString("120"))));
            await(allOf(withId(R.id.item_feedback), withText(R.string.item_unavailable)));
            onView(withId(R.id.item_buy)).check(matches(org.hamcrest.Matchers.not(isEnabled())));
            AuthScreenshot.capture(app, "configured-item-shop");
            onView(withId(R.id.item_badges)).perform(scrollTo(), click());
            await(allOf(withId(R.id.badges_summary), withText(containsString("0/3"))));
            AuthScreenshot.capture(app, "configured-badge-catalog");
        } finally {
            app.authRequired = false;
        }
    }

    private static void shell(String command) {
        try (var parcel = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
             var output = new java.io.FileInputStream(parcel.getFileDescriptor())) {
            while (output.read() != -1) { }
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        }
    }

    private static void await(org.hamcrest.Matcher<android.view.View> matcher) {
        for (int count = 0; ; count++) {
            try {
                onView(matcher).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException error) {
                if (count >= 40) throw error;
                SystemClock.sleep(250);
            }
        }
    }
}
