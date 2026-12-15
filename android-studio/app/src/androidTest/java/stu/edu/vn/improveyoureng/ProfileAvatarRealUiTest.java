package stu.edu.vn.improveyoureng;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.PerformException;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.repository.MockTopicRepository;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.*;

public class ProfileAvatarRealUiTest {
    @Test public void savePhotoAndRestoreItAfterLogin() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("avatarFixture")));
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var app = (TestTopicApplication) instrumentation.getTargetContext().getApplicationContext();
        var auth = new TestTopicApplication.TrackingAuth(app.getAuthRepository());
        var topics = new TestTopicApplication.TrackingRepository(new MockTopicRepository());
        app.authRepository = auth;
        app.authRequired = true;
        app.repository = topics;
        IdlingRegistry.getInstance().register(auth.idle, topics.idle);
        String email = "avatar-ui-" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        String password = UUID.randomUUID().toString();

        try (var scenario = ActivityScenario.launch(AuthActivity.class)) {
            tap(R.id.auth_register);
            fill(R.id.auth_name, "Học viên thử nghiệm");
            fill(R.id.auth_email, email);
            fill(R.id.auth_password, password);
            fill(R.id.auth_confirmation, password);
            tap(R.id.auth_submit);
            fill(R.id.auth_password, password);
            tap(R.id.auth_submit);
            onView(withId(R.id.nav_profile)).perform(click());
            assertDefault(R.id.profile_avatar);

            tap(R.id.profile_edit);
            onView(withContentDescription(R.string.profile_avatar_preview)).check(matches(isDisplayed()));
            boolean camera = "true".equals(InstrumentationRegistry.getArguments().getString("avatarCamera"));
            if (camera) {
                activateWithKeyboard(R.id.profile_take_photo);
                clickSystemNode(node -> resource(node, "shutter_button"));
                clickSystemNode(node -> resource(node, "done_button") || resource(node, "confirm_button"));
            } else {
                tap(R.id.profile_pick_photo);
                clickSystemNode(node -> "Cancel".contentEquals(node.getContentDescription() == null
                        ? "" : node.getContentDescription()));
                assertDefault(R.id.profile_edit_avatar);
                tap(R.id.profile_pick_photo);
                clickSystemNode(node -> node.isClickable() && node.getContentDescription() != null
                        && node.getContentDescription().toString().startsWith("Photo taken on"));
            }
            Bitmap chosen = photo(R.id.profile_edit_avatar);
            int center = chosen.getPixel(128, 128);
            if (!camera) {
                assertTrue("Expected the staged gallery fixture", Color.red(center) > 215
                        && Color.green(center) > 165 && Color.blue(center) < 175);
            }
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED).iterator().next().recreate());
            assertEquals(center, photo(R.id.profile_edit_avatar).getPixel(128, 128));
            String source = camera ? "camera" : "gallery";
            AuthScreenshot.capture(app, "avatar-" + source + "-preview");
            tap(R.id.profile_submit);
            assertEquals(center, photo(R.id.profile_avatar).getPixel(128, 128));
            AuthScreenshot.capture(app, "avatar-" + source + "-profile");

            tap(R.id.logout_button);
            tap(R.id.auth_login);
            fill(R.id.auth_email, email);
            fill(R.id.auth_password, password);
            tap(R.id.auth_submit);
            onView(withId(R.id.nav_profile)).perform(click());
            Bitmap fromServer = photo(R.id.profile_avatar);
            assertEquals(Color.red(center), Color.red(fromServer.getPixel(128, 128)), 14);
            assertEquals(Color.green(center), Color.green(fromServer.getPixel(128, 128)), 14);
        } finally {
            IdlingRegistry.getInstance().unregister(auth.idle, topics.idle);
            app.authRequired = false;
            app.authRepository = null;
            app.repository = null;
            app.testSessionStore().clear();
        }
    }

    private static void assertDefault(int id) {
        onView(withId(id)).check((view, failure) -> {
            if (failure != null) throw failure;
            assertFalse(((ImageView) view).getDrawable() instanceof BitmapDrawable);
        });
    }

    private static Bitmap photo(int id) {
        var bitmap = new AtomicReference<Bitmap>();
        for (int i = 0; i < 60; i++) {
            try {
                onView(withId(id)).check((view, failure) -> {
                    if (failure != null) throw failure;
                    var drawable = ((ImageView) view).getDrawable();
                    if (drawable instanceof BitmapDrawable) {
                        bitmap.set(((BitmapDrawable) drawable).getBitmap());
                    }
                });
                if (bitmap.get() != null) return bitmap.get();
            } catch (NoMatchingViewException waitingForActivity) {
                // The platform picker or camera can still be closing.
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Expected an avatar bitmap in view " + id);
    }

    private static boolean resource(AccessibilityNodeInfo node, String id) {
        return node.getViewIdResourceName() != null && node.getViewIdResourceName().endsWith(":id/" + id);
    }

    private static void clickSystemNode(Predicate<AccessibilityNodeInfo> match) {
        var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        for (int i = 0; i < 250; i++) {
            if (clickNode(automation.getRootInActiveWindow(), match)) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Expected a control in the Android picker or camera");
    }

    private static boolean clickNode(AccessibilityNodeInfo node, Predicate<AccessibilityNodeInfo> match) {
        if (node == null) return false;
        if (node.isVisibleToUser() && match.test(node) && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (clickNode(node.getChild(i), match)) return true;
        }
        return false;
    }

    private static void activateWithKeyboard(int id) {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        for (int i = 0; i < 8; i++) {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
            try {
                onView(withId(id)).check(matches(hasFocus()));
            } catch (AssertionError notFocusedYet) {
                continue;
            }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
            return;
        }
        throw new AssertionError("Expected the avatar control in the keyboard focus order");
    }

    private static void tap(int id) {
        try {
            onView(withId(id)).perform(scrollTo(), click());
        } catch (PerformException clipped) {
            onView(allOf(isDisplayed(), isAssignableFrom(NestedScrollView.class))).perform(swipeUp());
            onView(withId(id)).perform(scrollTo(), click());
        }
    }

    private static void fill(int id, String value) {
        onView(withId(id)).perform(scrollTo(), replaceText(value), closeSoftKeyboard());
    }
}
