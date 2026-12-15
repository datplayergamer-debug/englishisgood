package stu.edu.vn.improveyoureng;

import android.os.*;
import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.*;
import androidx.test.espresso.idling.CountingIdlingResource;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

public class AuthFlowTest {
    private TestTopicApplication app;
    private FakeAuth auth;
    @Before public void setup() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        app=(TestTopicApplication)context.getApplicationContext();auth=new FakeAuth();app.authRepository=auth;app.authRequired=true;
        app.repository=new TestTopicApplication.TrackingRepository(new MockTopicRepository());
        app.notebookRepository=new MockNotebookRepository();
        IdlingRegistry.getInstance().register(auth.idle,app.repository.idle);
    }
    @After public void cleanup() {
        IdlingRegistry.getInstance().unregister(auth.idle,app.repository.idle);
        app.authRequired=false;app.authRepository=null;
    }
    @Test public void registerRequiresLoginThenLogoutCannotReturnToLearning() {
        try(ActivityScenario<AuthActivity> scenario=ActivityScenario.launch(AuthActivity.class)) {
            capture("auth-welcome");onView(withId(R.id.auth_register)).perform(scrollTo(),click());
            fill(R.id.auth_name,"Người học");fill(R.id.auth_email,"learner@example.test");
            fill(R.id.auth_password,"correct-password");fill(R.id.auth_confirmation,"correct-password");capture("auth-register");
            onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
            onView(withText("Đăng ký thành công. Vui lòng đăng nhập.")).check(matches(isDisplayed()));
            onView(withId(R.id.auth_email)).check(matches(withText("learner@example.test")));
            assertFalse(auth.session);assertEquals(0,auth.logins);capture("auth-register-success-login");
            fill(R.id.auth_password,"correct-password");onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
            onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));assertTrue(auth.session);
            onView(withId(R.id.nav_profile)).perform(click());
            onView(withId(R.id.logout_button)).perform(click());
            onView(withId(R.id.auth_login)).check(matches(isDisplayed()));assertFalse(auth.session);
        }
        try(ActivityScenario<AuthActivity> reopened=ActivityScenario.launch(AuthActivity.class)) {
            onView(withId(R.id.auth_login)).check(matches(isDisplayed()));
        }
    }
    @Test public void errorRetryAndRecreateKeepEmailButNeverPassword() {
        try(ActivityScenario<AuthActivity> scenario=ActivityScenario.launch(AuthActivity.class)) {
            onView(withId(R.id.auth_login)).perform(scrollTo(),click());fill(R.id.auth_email,"learner@example.test");
            fill(R.id.auth_password,"incorrect-password");onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
            onView(withText("Email hoặc mật khẩu không đúng.")).check(matches(isDisplayed()));capture("auth-login-error");
            scenario.recreate();onView(withId(R.id.auth_email)).check(matches(withText("learner@example.test")));
            onView(withId(R.id.auth_password)).check(matches(withText("")));
            auth.networkError=true;fill(R.id.auth_password,"correct-password");onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
            onView(withText("Cần kết nối mạng để đăng nhập. Hãy bật Wi-Fi hoặc dữ liệu di động rồi thử lại.")).check(matches(isDisplayed()));assertFalse(auth.session);
            auth.networkError=false;onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
            onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
        }
    }
    @Test public void largeTextLandscapeKeyboardPasswordToggleAndEnterWork() throws Exception {
        String original=android.provider.Settings.System.getString(app.getContentResolver(),android.provider.Settings.System.FONT_SCALE);
        String accel=android.provider.Settings.System.getString(app.getContentResolver(),"accelerometer_rotation");
        String rotation=android.provider.Settings.System.getString(app.getContentResolver(),"user_rotation");
        shell("settings put system font_scale 1.5");
        try(ActivityScenario<AuthActivity> scenario=ActivityScenario.launch(AuthActivity.class)) {
            onView(withId(R.id.auth_login)).perform(scrollTo(),click());
            scenario.onActivity(a -> a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
            fill(R.id.auth_email,"learner@example.test");fill(R.id.auth_password,"correct-password");
            onView(org.hamcrest.Matchers.allOf(withId(com.google.android.material.R.id.text_input_end_icon),withEffectiveVisibility(Visibility.VISIBLE))).perform(scrollTo(),click());
            scenario.onActivity(a -> assertNull(((android.widget.EditText)a.findViewById(R.id.auth_password)).getTransformationMethod()));
            onView(org.hamcrest.Matchers.allOf(withId(com.google.android.material.R.id.text_input_end_icon),withEffectiveVisibility(Visibility.VISIBLE))).perform(scrollTo(),click());
            onView(withId(R.id.auth_password)).perform(scrollTo(),click());
            scenario.onActivity(a -> ((android.view.inputmethod.InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                    .showSoftInput(a.findViewById(R.id.auth_password),android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));
            java.util.concurrent.atomic.AtomicBoolean keyboard=new java.util.concurrent.atomic.AtomicBoolean();
            for(int attempt=0;attempt<20 && !keyboard.get();attempt++) {
                scenario.onActivity(a -> keyboard.set(androidx.core.view.ViewCompat.getRootWindowInsets(a.findViewById(R.id.main))
                        .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())));
                if(!keyboard.get())Thread.sleep(100);
            }
            assertTrue("Keyboard must be visible for this layout check",keyboard.get());
            onView(withId(R.id.auth_submit)).perform(scrollTo()).check(matches(isDisplayed()));capture("auth-login-landscape-font150-keyboard");
            Espresso.closeSoftKeyboard();
            scenario.onActivity(a -> a.findViewById(R.id.auth_email).requestFocus());
            onView(withId(R.id.auth_email)).perform(pressKey(android.view.KeyEvent.KEYCODE_TAB));
            scenario.onActivity(a -> assertNotEquals(R.id.auth_email,a.getCurrentFocus().getId()));
            scenario.onActivity(a -> a.findViewById(R.id.auth_submit).requestFocus());
            onView(withId(R.id.auth_submit)).perform(pressKey(android.view.KeyEvent.KEYCODE_ENTER));
            onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
        } finally {
            shell("settings put system font_scale "+(original==null?"1.0":original));
            shell("settings put system accelerometer_rotation "+(accel==null?"0":accel));shell("settings put system user_rotation "+(rotation==null?"0":rotation));
        }
    }
    private void shell(String command) throws Exception {
        try(android.os.ParcelFileDescriptor fd=InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
            java.io.FileInputStream in=new java.io.FileInputStream(fd.getFileDescriptor())) { while(in.read()!=-1) {} }
    }
    private void fill(int id,String value) { onView(withId(id)).perform(scrollTo(),replaceText(value),androidx.test.espresso.action.ViewActions.closeSoftKeyboard()); }
    private void capture(String name) { AuthScreenshot.capture(app,name); }
    static final class FakeAuth implements AuthRepository {
        final CountingIdlingResource idle=new CountingIdlingResource("Auth requests");
        boolean session,networkError;int logins;
        final Handler handler=new Handler(Looper.getMainLooper());
        final UserProfile user=new UserProfile(1,"learner@example.test","Người học",null,"USER");
        public boolean hasSession() { return session; }
        public TopicRepository.Request register(String n,String e,String p,Callback<Void> cb) { return deliver(() -> cb.onSuccess(null)); }
        public TopicRepository.Request login(String e,String p,Callback<UserProfile> cb) {
            logins++;return deliver(() -> {
                if(networkError)cb.onError(new ApiError("NETWORK_ERROR","Không kết nối được máy chủ."));
                else if(!"correct-password".equals(p))cb.onError(new ApiError("INVALID_CREDENTIALS","Email hoặc mật khẩu không đúng."));
                else { session=true;cb.onSuccess(user); }
            });
        }
        public TopicRepository.Request restore(Callback<UserProfile> cb) { return deliver(() -> { if(session)cb.onSuccess(user);else cb.onError(new ApiError("AUTH_REQUIRED","Hết phiên")); }); }
        public TopicRepository.Request updateProfile(long owner, String name, byte[] photo, Callback<UserProfile> cb) {
            throw new UnsupportedOperationException();
        }
        public TopicRepository.Request loadAvatar(long owner, Callback<byte[]> cb) {
            throw new AssertionError("Avatar loading is not part of this test");
        }
        public TopicRepository.Request changePassword(String current, String replacement, Callback<Void> cb) {
            throw new UnsupportedOperationException();
        }
        public TopicRepository.Request logout(Callback<String> cb) { session=false;return deliver(() -> cb.onSuccess("Đã đăng xuất.")); }
        private TopicRepository.Request deliver(Runnable action) {
            idle.increment();AtomicBoolean cancelled=new AtomicBoolean();
            handler.postDelayed(() -> { try { if(!cancelled.get())action.run(); }finally { idle.decrement(); } },100);
            return () -> cancelled.set(true);
        }
    }
}
