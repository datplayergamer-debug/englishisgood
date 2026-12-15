package stu.edu.vn.improveyoureng;

import androidx.test.core.app.ActivityScenario;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import stu.edu.vn.improveyoureng.data.repository.MockTopicRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteAuthRepository;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBackUnconditionally;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

public class ProfileRealUiTest {
    @Test public void renameAndChangePasswordAgainstBackend() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("realAuth")));
        var app = (TestTopicApplication) instrumentation.getTargetContext().getApplicationContext();
        var auth = new TestTopicApplication.TrackingAuth(app.getAuthRepository());
        var topics = new TestTopicApplication.TrackingRepository(new MockTopicRepository());
        app.authRepository = auth;
        app.authRequired = true;
        app.repository = topics;
        var store = app.testSessionStore();
        IdlingRegistry.getInstance().register(auth.idle, topics.idle);
        String email = "profile-ui-" + UUID.randomUUID() + "@example.test";
        String oldPassword = UUID.randomUUID().toString();
        String newPassword = UUID.randomUUID().toString();

        try (ActivityScenario<AuthActivity> scenario = ActivityScenario.launch(AuthActivity.class)) {
            tap(R.id.auth_register);
            fill(R.id.auth_name, "Tên hồ sơ ban đầu");
            fill(R.id.auth_email, email);
            fill(R.id.auth_password, oldPassword);
            fill(R.id.auth_confirmation, oldPassword);
            tap(R.id.auth_submit);
            fill(R.id.auth_password, oldPassword);
            tap(R.id.auth_submit);
            openProfile();
            onView(withId(R.id.profile_email)).check(matches(withText(email)));
            onView(withId(R.id.profile_name)).check(matches(withText("Tên hồ sơ ban đầu")));
            AuthScreenshot.capture(app, "profile-51");

            tap(R.id.profile_edit);
            onView(withId(R.id.profile_edit_email)).check(matches(withText(email)));
            AuthScreenshot.capture(app, "profile-51-edit");
            fill(R.id.profile_edit_name, "   ");
            tap(R.id.profile_submit);
            onView(withText(R.string.profile_invalid_name)).check(matches(isDisplayed()));
            fill(R.id.profile_edit_name, new String(new char[101]).replace('\0', 'x'));
            tap(R.id.profile_submit);
            onView(withText(R.string.profile_invalid_name)).check(matches(isDisplayed()));
            fill(R.id.profile_edit_name, "  Tên hồ sơ mới  ");
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED).iterator().next().recreate());
            onView(withId(R.id.profile_edit_name)).check(matches(withText("  Tên hồ sơ mới  ")));
            var offline = new TestTopicApplication.TrackingAuth(
                    new RemoteAuthRepository("http://127.0.0.1:1/api/v1", store, () -> {}));
            IdlingRegistry.getInstance().register(offline.idle);
            try {
                instrumentation.runOnMainSync(() -> app.authRepository = offline);
                tap(R.id.profile_submit);
                onView(withText("Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại."))
                        .check(matches(isDisplayed()));
                onView(withId(R.id.profile_edit_name)).check(matches(withText("  Tên hồ sơ mới  ")));
                assertNotNull(store.read());
            } finally {
                instrumentation.runOnMainSync(() -> app.authRepository = auth);
                IdlingRegistry.getInstance().unregister(offline.idle);
            }
            tap(R.id.profile_submit);
            onView(withId(R.id.profile_name)).check(matches(withText("Tên hồ sơ mới")));
            assertEquals("Tên hồ sơ mới", store.read().user.displayName);

            tap(R.id.open_attempt_history);
            for (int attempt = 0; ; attempt++) {
                try {
                    onView(withId(R.id.attempt_empty)).check(matches(isDisplayed()));
                    break;
                } catch (AssertionError pending) {
                    if (attempt >= 50) throw pending;
                    android.os.SystemClock.sleep(100);
                }
            }
            pressBackUnconditionally();
            tap(R.id.profile_password);
            AuthScreenshot.capture(app, "profile-51-password");
            fill(R.id.profile_current_password, "wrong-current-password");
            fill(R.id.profile_new_password, newPassword);
            fill(R.id.profile_confirm_password, oldPassword);
            tap(R.id.profile_submit);
            onView(withText(R.string.profile_password_mismatch)).check(matches(isDisplayed()));
            fill(R.id.profile_confirm_password, newPassword);
            tap(R.id.profile_submit);
            onView(withText("Mật khẩu hiện tại không đúng.")).check(matches(isDisplayed()));
            assertNotNull(store.read());

            fill(R.id.profile_current_password, oldPassword);
            tap(R.id.profile_submit);
            onView(withText(R.string.profile_password_changed)).check(matches(isDisplayed()));
            assertFalse(auth.hasSession());
            assertNull(store.read());
            pressBackUnconditionally();
            onView(withId(R.id.auth_login)).check(matches(isDisplayed()));
            onView(withId(R.id.auth_login)).perform(click());
            fill(R.id.auth_email, email);
            fill(R.id.auth_password, oldPassword);
            tap(R.id.auth_submit);
            onView(withText("Email hoặc mật khẩu không đúng.")).check(matches(isDisplayed()));
            fill(R.id.auth_password, newPassword);
            tap(R.id.auth_submit);
            openProfile();
            onView(withId(R.id.profile_name)).check(matches(withText("Tên hồ sơ mới")));
            tap(R.id.logout_button);
            onView(withId(R.id.auth_login)).check(matches(isDisplayed()));
            assertNull(store.read());
        } finally {
            IdlingRegistry.getInstance().unregister(auth.idle, topics.idle);
            app.authRequired = false;
            app.authRepository = null;
            app.repository = null;
            store.clear();
        }
    }

    private static void openProfile() {
        onView(withId(R.id.nav_profile)).perform(click());
    }

    private static void tap(int id) {
        onView(withId(id)).perform(scrollTo(), click());
    }

    private static void fill(int id, String value) {
        onView(withId(id)).perform(scrollTo(), replaceText(value), closeSoftKeyboard());
    }
}
