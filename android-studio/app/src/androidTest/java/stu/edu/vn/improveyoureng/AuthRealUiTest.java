package stu.edu.vn.improveyoureng;

import android.content.*;
import android.graphics.Bitmap;
import java.io.*;
import java.util.UUID;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.*;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.*;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.remote.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

public class AuthRealUiTest {
    @Test public void realUiRegistrationLoginRestartRefreshAndLogout() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("realAuth")));
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();TestTopicApplication app=(TestTopicApplication)context.getApplicationContext();
        EncryptedSessionStore store=app.testSessionStore();store.clear();
        TestTopicApplication.TrackingAuth auth=new TestTopicApplication.TrackingAuth(new RemoteAuthRepository(BuildConfig.API_BASE_URL,store,() -> app.notebookRepository=new MockNotebookRepository()));
        app.authRepository=auth;app.authRequired=true;app.repository=new TestTopicApplication.TrackingRepository(new MockTopicRepository());
        IdlingRegistry.getInstance().register(auth.idle,app.repository.idle);
        String email="auth-ui-"+UUID.randomUUID()+"@example.test";
        try {
            try(ActivityScenario<AuthActivity> scenario=ActivityScenario.launch(AuthActivity.class)) {
                onView(withId(R.id.auth_register)).perform(scrollTo(),click());
                fill(R.id.auth_name,"Học viên thử nghiệm");fill(R.id.auth_email,email);
                fill(R.id.auth_password,"ui-test-password-123");fill(R.id.auth_confirmation,"ui-test-password-123");
                onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
                onView(withText("Đăng ký thành công. Vui lòng đăng nhập.")).check(matches(isDisplayed()));
                assertFalse(auth.hasSession());assertNull(store.read());capture(app,"auth-real-register-to-login");
                fill(R.id.auth_password,"ui-test-password-123");onView(withId(R.id.auth_submit)).perform(scrollTo(),click());
                onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));capture(app,"auth-real-main");
                AuthSession first=store.read();assertNotNull(first);
                boolean shortJwt="true".equals(InstrumentationRegistry.getArguments().getString("shortJwt"));
                if(shortJwt) {
                    assertTrue("Start a dev Backend with --auth.access-seconds=20 for this check",first.expiresAt-System.currentTimeMillis()<30000);
                    Thread.sleep(Math.max(0,first.expiresAt-System.currentTimeMillis()+6500));
                }
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> context.startActivity(new Intent(context,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                Espresso.onIdle();
                onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
                AuthSession after=store.read();assertNotNull(after);assertEquals(first.user.id,after.user.id);
                boolean rotated=!first.refreshToken.equals(after.refreshToken);
                if(shortJwt)assertTrue(rotated);capture(app,"auth-real-restored");
                onView(withId(R.id.nav_profile)).perform(click());
                onView(withId(R.id.logout_button)).perform(click());onView(withId(R.id.auth_login)).check(matches(isDisplayed()));assertNull(store.read());
                File directory=AuthScreenshot.directory(app);
                try(FileWriter out=new FileWriter(new File(directory,"auth-real-ui-summary.json"))) {
                    out.write(new JSONObject().put("email",email).put("registrationRequiredLogin",true).put("encryptedSessionRestored",true)
                            .put("serverJwtActuallyExpired",shortJwt).put("refreshRotatedWithoutPassword",rotated).put("logoutClearedBothTokens",true).toString(2));
                }
            }
        } finally { IdlingRegistry.getInstance().unregister(auth.idle,app.repository.idle);app.authRequired=false;app.authRepository=null;store.clear(); }
    }
    private void fill(int id,String value) { onView(withId(id)).perform(scrollTo(),replaceText(value),closeSoftKeyboard()); }
    private void capture(TestTopicApplication app,String name) { AuthScreenshot.capture(app,name); }
}
