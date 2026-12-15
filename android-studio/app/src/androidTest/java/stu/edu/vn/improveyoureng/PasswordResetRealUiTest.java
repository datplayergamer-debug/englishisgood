package stu.edu.vn.improveyoureng;

import android.os.SystemClock;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.hamcrest.Matcher;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;

public final class PasswordResetRealUiTest {
    @Test public void requestsSmtpCodeResetsPasswordAndSignsIn() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        String email = args.getString("resetFixtureEmail");
        String password = args.getString("resetFixturePassword");
        String inbox = args.getString("resetFixtureInbox");
        String layout = args.getString("resetFixtureLayout", "normal");
        boolean manualCode = "true".equals(args.getString("resetFixtureManual"));
        int deliverySeconds = Integer.parseInt(args.getString("resetFixtureDeliverySeconds", "10"));
        Assume.assumeNotNull(email, password);
        Assume.assumeTrue(manualCode || inbox != null);
        var app = (TestTopicApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        app.authRequired = true;
        try (var screen = ActivityScenario.launch(AuthActivity.class)) {
            onView(withId(R.id.auth_login)).perform(scrollTo(), click());
            await(withId(R.id.auth_forgot));
            onView(withId(R.id.auth_forgot)).perform(scrollTo(), click());
            await(withText("Lấy lại nhịp học."));
            AuthScreenshot.capture(app, "reset-email-" + layout);
            onView(withId(R.id.reset_value)).perform(scrollTo(), replaceText(email), closeSoftKeyboard());
            onView(withId(R.id.reset_submit)).perform(scrollTo(), click());
            await(withText("Kiểm tra hộp thư của bạn."));
            AuthScreenshot.capture(app, "reset-code-" + layout);
            if (manualCode) {
                await(withText("Một khởi đầu mới."), deliverySeconds * 5);
            } else {
                String code = receivedCode(inbox, deliverySeconds);
                String wrong = "000000".equals(code) ? "111111" : "000000";
                onView(withId(R.id.reset_value)).perform(scrollTo(), replaceText(wrong), closeSoftKeyboard());
                onView(withId(R.id.reset_submit)).perform(scrollTo(), click());
                await(allOf(withId(R.id.auth_message), withText(containsString("không còn hợp lệ"))));
                onView(withId(R.id.reset_value)).perform(scrollTo(), click(), replaceText(code), pressImeActionButton());
                await(withText("Một khởi đầu mới."));
            }
            AuthScreenshot.capture(app, "reset-password-" + layout);
            onView(withId(R.id.reset_value)).perform(scrollTo(), replaceText(password), closeSoftKeyboard());
            onView(withId(R.id.reset_confirmation)).perform(scrollTo(), replaceText(password + "x"), closeSoftKeyboard());
            onView(withId(R.id.reset_submit)).perform(scrollTo(), click());
            await(withText("Mật khẩu nhập lại chưa khớp."));
            onView(withId(R.id.reset_confirmation)).perform(scrollTo(), replaceText(password), closeSoftKeyboard());
            onView(withId(R.id.reset_submit)).perform(scrollTo(), click());
            await(withText("Đã đặt lại mật khẩu. Vui lòng đăng nhập bằng mật khẩu mới."));
            onView(withId(R.id.auth_email)).check(matches(withText(email)));
            onView(withId(R.id.auth_password)).perform(scrollTo(), replaceText(password), closeSoftKeyboard());
            onView(withId(R.id.auth_submit)).perform(scrollTo(), click());
            await(withId(R.id.home_daily));
        } finally {
            app.authRequired = false;
        }
    }

    private static String receivedCode(String url, int deliverySeconds) throws Exception {
        for (int i = 0; i < deliverySeconds * 4; i++) {
            var connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(1000);
            connection.setReadTimeout(1000);
            try {
                if (connection.getResponseCode() == 200) {
                    try (var input = connection.getInputStream()) {
                        String code = new String(input.readAllBytes(), StandardCharsets.US_ASCII).trim();
                        if (code.matches("[0-9]{6}")) return code;
                    }
                }
            } finally {
                connection.disconnect();
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("The test inbox did not provide a verification code.");
    }

    private static void await(Matcher<View> matcher) {
        await(matcher, 60);
    }

    private static void await(Matcher<View> matcher, int attempts) {
        for (int i = 0; ; i++) {
            try {
                onView(matcher).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException error) {
                if (i >= attempts) throw error;
                SystemClock.sleep(200);
            }
        }
    }
}
