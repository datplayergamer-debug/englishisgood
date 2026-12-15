package stu.edu.vn.improveyoureng;

import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TestName;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public final class AiRealUiTest {
    private static final String WORD = "reframe";
    private static final String SENTENCE = "I recieved your email.";
    private static final String CORRECTED = "I received your email.";
    private TestTopicApplication app;
    @Rule public final TestName test = new TestName();

    @Before public void signIn() throws Exception {
        var arguments = InstrumentationRegistry.getArguments();
        assumeTrue("true".equals(arguments.getString("realAi")));
        if (test.getMethodName().startsWith("acceptance")) {
            String mode = test.getMethodName().equals("acceptanceWithLiveGemini") ? "live" : "fixture";
            assumeTrue(mode.equals(arguments.getString("aiAcceptance")));
        }
        app = (TestTopicApplication) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        app.authRequired = true;
        var auth = app.getAuthRepository();
        String email = "ai-ui-" + UUID.randomUUID() + "@example.test";
        String password = "fixture-login-123";
        AiRealUiTest.<Void>await(cb -> auth.register("Học viên kiểm thử", email, password, cb));
        AiRealUiTest.<UserProfile>await(cb -> auth.login(email, password, cb));
    }

    @After public void signOut() throws Exception {
        if (app != null) {
            AiRealUiTest.<String>await(cb -> app.getAuthRepository().logout(cb));
            app.authRequired = false;
        }
    }

    @Test public void opensLookupSavesSnapshotChecksSpellingAndRemoves() throws Exception {
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            tap(R.id.nav_ai);
            shown(withId(R.id.ai_word_input));
            capture("31-tra-tu");
            fillWord(WORD);
            onView(withId(R.id.ai_word_input)).perform(pressImeActionButton());
            shown(allOf(withId(R.id.ai_result_word), withText(WORD)));
            capture("32-ket-qua");
            tapScrolled(R.id.ai_save);
            shown(allOf(withId(R.id.ai_save), withText(R.string.ai_saved)));
            onView(withId(R.id.ai_save)).check(matches(not(isEnabled())));
            removeAiEntry();
            tap(R.id.nav_ai);
            onView(withId(R.id.ai_save)).perform(bringIntoView());
            shown(allOf(withId(R.id.ai_save), withText(R.string.ai_save), isEnabled()));
            tapScrolled(R.id.ai_save);
            shown(allOf(withId(R.id.ai_save), withText(R.string.ai_saved)));
            tapScrolled(R.id.ai_mode_practice);
            onView(withId(R.id.ai_mode_practice)).check((view, missing) -> {
                if (missing != null) throw missing;
                var button = (TextView) view;
                var layout = button.getLayout();
                int last = layout.getLineCount() - 1;
                assertEquals(0, layout.getEllipsisCount(last));
                assertEquals(button.getText().length(), layout.getLineEnd(last));
            });
            capture("34-luyen-cau");

            onView(withId(R.id.ai_sentence_input)).perform(bringIntoView(), click(), typeText(SENTENCE), closeSoftKeyboard());
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_original), withText(SENTENCE)));
            onView(withId(R.id.ai_suggested)).perform(bringIntoView())
                    .check(matches(allOf(isDisplayed(), withText(CORRECTED))));
            onView(withId(R.id.ai_translation)).perform(bringIntoView())
                    .check(matches(allOf(isDisplayed(), withText("Tôi đã nhận được email của bạn."))));
            capture("translation-spelling-corrected");
            tapScrolled(R.id.ai_copy);
            onView(withId(R.id.ai_heading)).perform(bringIntoView());
            capture("36-gop-y");
            onView(withId(R.id.ai_issue_type)).perform(bringIntoView())
                    .check(matches(withText(containsString("recieved"))));
            tapScrolled(R.id.ai_edit);
            shown(allOf(withId(R.id.ai_sentence_input), withText(SENTENCE)));
            enterSentence(CORRECTED);
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_status), withText(R.string.ai_spelling_correct)));
            onView(withId(R.id.ai_correction)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.ai_translation)).perform(bringIntoView())
                    .check(matches(allOf(isDisplayed(), withText("Tôi đã nhận được email của bạn."))));
            capture("translation-no-spelling-errors");
            scenario.onActivity(activity -> activity.setRequestedOrientation(
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
            waitForOrientation(scenario, android.content.res.Configuration.ORIENTATION_LANDSCAPE);
            onView(withId(R.id.ai_translation)).perform(bringIntoView())
                    .check(matches(allOf(isDisplayed(), withText("Tôi đã nhận được email của bạn."))));
            capture("translation-landscape");
            scenario.onActivity(activity -> activity.setRequestedOrientation(
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
            waitForOrientation(scenario, android.content.res.Configuration.ORIENTATION_PORTRAIT);
            tapScrolled(R.id.ai_another);
            shown(allOf(withId(R.id.ai_sentence_input), withText("")));
            tapScrolled(R.id.ai_submit);
            shown(withText(R.string.ai_invalid_sentence));

            removeAiEntry();
            tap(R.id.nav_ai);
            tapScrolled(R.id.ai_mode_lookup);
            fillWord("confident");
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_result_word), withText("confident")));
            tapScrolled(R.id.ai_save);
            shown(allOf(withId(R.id.ai_save), withText(R.string.ai_saved)));
            tap(R.id.nav_notebook);
            shown(allOf(withId(R.id.word), withText("confident")));
            onView(allOf(withId(R.id.word), withText("confident"))).perform(click());
            shown(withId(R.id.word_detail_heading));
        }
    }

    @Test public void showsValidationServiceRetryAndServerRateLimit() throws Exception {
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            tap(R.id.nav_ai);
            shown(withId(R.id.ai_word_input));
            fillWord("a".repeat(51));
            tapScrolled(R.id.ai_submit);
            shown(withText(R.string.ai_invalid_word));

            fillWord("retryword");
            tapScrolled(R.id.ai_submit);
            shown(withId(R.id.ai_error_message));
            onView(withId(R.id.ai_error_message)).check(matches(withText(containsString("tạm gián đoạn"))));
            capture("33-loi-dich-vu");
            tap(R.id.ai_retry);
            shown(allOf(withId(R.id.ai_result_word), withText("retryword")));
            tap(R.id.ai_back);
            shown(allOf(withId(R.id.ai_word_input), withText("retryword")));

            for (int i = 0; i < 13; i++) assertEquals(200, lookupFromFixture());
            fillWord(WORD);
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_retry), withText(startsWith("Thử lại sau "))));
            onView(withId(R.id.ai_retry)).check(matches(not(isEnabled())));
            capture("gioi-han-429");
        }
    }

    @Test public void acceptanceRecoversFromAndroidOffline() throws Exception {
        var network = app.getSystemService(ConnectivityManager.class);
        assertNotNull("Emulator needs to start online", network.getActiveNetwork());
        boolean wifiWasOn = "1".equals(shell("settings get global wifi_on"));
        boolean dataWasOn = "1".equals(shell("settings get global mobile_data"));
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            tap(R.id.nav_ai);
            shown(withId(R.id.ai_word_input));
            fillWord(WORD);
            try {
                shell("svc wifi disable");
                shell("svc data disable");
                waitForNetwork(network, false);
                tapScrolled(R.id.ai_submit);
                shown(allOf(withId(R.id.ai_error_message), withText(containsString("Không kết nối"))));
                capture("android-mat-mang");
                tap(R.id.ai_back);
                shown(allOf(withId(R.id.ai_word_input), withText(WORD)));
                tapScrolled(R.id.ai_submit);
                shown(withId(R.id.ai_error_message));
            } finally {
                if (dataWasOn) shell("svc data enable");
                if (wifiWasOn) shell("svc wifi enable");
            }
            waitForNetwork(network, true);
            tap(R.id.ai_retry);
            shown(allOf(withId(R.id.ai_result_word), withText(WORD)));
            capture("android-khoi-phuc");
        }
    }

    @Test public void acceptanceHandlesProviderTimeoutInvalidResponseAndDisconnect() throws Exception {
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            tap(R.id.nav_ai);
            shown(withId(R.id.ai_word_input));
            fillWord("timeoutword");
            long started = SystemClock.elapsedRealtime();
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_error_message), withText(containsString("quá thời gian chờ"))), 22000);
            long elapsed = SystemClock.elapsedRealtime() - started;
            assertTrue("Unexpected timeout measured on Android: " + elapsed + " ms", elapsed >= 14000 && elapsed < 20000);
            System.out.printf("AI_TIMEOUT_ANDROID elapsed_ms=%d%n", elapsed);
            capture("gemini-qua-thoi-gian");
            tap(R.id.ai_retry);
            shown(allOf(withId(R.id.ai_result_word), withText("timeoutword")));

            tap(R.id.ai_back);
            fillWord("structureword");
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_error_message), withText(containsString("không hợp lệ"))));
            capture("gemini-sai-cau-truc");
            tap(R.id.ai_retry);
            shown(allOf(withId(R.id.ai_result_word), withText("structureword")));

            tap(R.id.ai_back);
            fillWord("disconnectword");
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_error_message), withText(containsString("tạm gián đoạn"))));
            capture("gemini-mat-ket-noi");
            tap(R.id.nav_notebook);
            shown(withText(R.string.notebook_empty));
            tap(R.id.nav_learn);
            var topic = withText("Đời sống hằng ngày");
            shown(topic);
            onView(topic).perform(click());
            shown(withText("achieve"));
            capture("hoc-tu-khi-gemini-loi");
            pressBack();
            tap(R.id.nav_ai);
            shown(withId(R.id.ai_error_message));
            tap(R.id.ai_retry);
            shown(allOf(withId(R.id.ai_result_word), withText("disconnectword")));
            capture("gemini-khoi-phuc");
        }
    }

    @Test public void acceptancePracticeKeepsXpAndDailyTasks() throws Exception {
        var planBefore = accountObject("POST", "/me/daily-plans/today");
        long xpBefore = accountObject("GET", "/me/earned-xp").getLong("earnedXp");
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            openPracticeFromLookup();
            enterSentence("a".repeat(301));
            tapScrolled(R.id.ai_submit);
            onView(withId(R.id.ai_sentence_input_field)).check(matches(hasDescendant(withText(R.string.ai_invalid_sentence))));
            enterSentence(SENTENCE);
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_original), withText(SENTENCE)));
            onView(withId(R.id.ai_suggested)).perform(bringIntoView())
                    .check(matches(withText(CORRECTED)));
            capture("luyen-cau-khong-cong-diem");
        }
        var planAfter = accountObject("POST", "/me/daily-plans/today");
        long xpAfter = accountObject("GET", "/me/earned-xp").getLong("earnedXp");
        assertEquals(xpBefore, xpAfter);
        assertEquals(planBefore.getLong("id"), planAfter.getLong("id"));
        assertEquals(planBefore.getString("status"), planAfter.getString("status"));
        assertEquals(planBefore.getInt("earnedPoints"), planAfter.getInt("earnedPoints"));
        assertEquals(planBefore.getJSONArray("tasks").toString(), planAfter.getJSONArray("tasks").toString());
        System.out.printf("AI_PRACTICE_POINTS xp_before=%d xp_after=%d points_before=%d points_after=%d tasks_unchanged=%d%n",
                xpBefore, xpAfter, planBefore.getInt("earnedPoints"), planAfter.getInt("earnedPoints"),
                planAfter.getJSONArray("tasks").length());
    }

    @Test public void acceptanceWithLiveGemini() {
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            openPracticeFromLookup();
            enterSentence(SENTENCE);
            tapScrolled(R.id.ai_submit);
            shown(allOf(withId(R.id.ai_original), withText(SENTENCE)), 22000);
            onView(withId(R.id.ai_suggested)).perform(bringIntoView()).check(matches(not(withText(""))));
            capture("gemini-that-gop-y");
        }
    }

    private void openPracticeFromLookup() {
        tap(R.id.nav_ai);
        shown(withId(R.id.ai_word_input));
        fillWord("confident");
        tapScrolled(R.id.ai_submit);
        shown(allOf(withId(R.id.ai_result_word), withText("confident")), 22000);
        onView(withId(R.id.ai_meaning)).perform(bringIntoView()).check(matches(not(withText(""))));
        if ("live".equals(InstrumentationRegistry.getArguments().getString("aiAcceptance"))) {
            capture("gemini-that-tra-tu");
        }
        tapScrolled(R.id.ai_practice_result);
        shown(allOf(withId(R.id.ai_sentence_input), withText("")));
    }

    private static void enterSentence(String text) {
        onView(withId(R.id.ai_sentence_input)).perform(bringIntoView(), replaceText(text), closeSoftKeyboard());
    }

    private static void waitForNetwork(ConnectivityManager network, boolean online) {
        long deadline = SystemClock.elapsedRealtime() + 12000;
        while ((network.getActiveNetwork() != null) != online && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(200);
        }
        assertEquals("Unexpected emulator connectivity", online, network.getActiveNetwork() != null);
    }

    private static String shell(String command) throws IOException {
        try (var descriptor = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
             var stream = new FileInputStream(descriptor.getFileDescriptor())) {
            return readBody(stream).trim();
        }
    }

    private JSONObject accountObject(String method, String path) throws Exception {
        var connection = accountConnection(method, path);
        try {
            assertEquals(200, connection.getResponseCode());
            try (var stream = connection.getInputStream()) {
                return new JSONObject(readBody(stream));
            }
        } finally {
            connection.disconnect();
        }
    }

    private HttpURLConnection accountConnection(String method, String path) throws IOException {
        var connection = (HttpURLConnection) new URL(BuildConfig.API_BASE_URL + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestProperty("Authorization", "Bearer " + app.testSessionStore().read().accessToken);
        return connection;
    }

    private static String readBody(java.io.InputStream stream) throws IOException {
        try (var output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString("UTF-8");
        }
    }

    private void removeAiEntry() {
        tap(R.id.nav_notebook);
        shown(allOf(withId(R.id.word), withText(WORD)));
        onView(allOf(withId(R.id.word), withText(WORD))).perform(click());
        shown(allOf(withId(R.id.ai_result_word), withText(WORD)));
        AuthScreenshot.capture(app, "so-tay-tu-ai");
        tapScrolled(R.id.ai_remove);
        shown(withText(R.string.notebook_empty));
    }

    private int lookupFromFixture() throws IOException {
        var connection = accountConnection("POST", "/ai/word-lookup");
        try {
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            try (var out = connection.getOutputStream()) {
                out.write("{\"word\":\"reframe\"}".getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status == 200) try (var body = connection.getInputStream()) {
                byte[] buffer = new byte[1024];
                while (body.read(buffer) != -1) { /* Consume the fixture response. */ }
            }
            return status;
        } finally {
            connection.disconnect();
        }
    }

    private static <T> void await(Consumer<Callback<T>> start) throws Exception {
        var latch = new CountDownLatch(1);
        var error = new AtomicReference<ApiError>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> start.accept(new Callback<T>() {
            @Override public void onSuccess(T value) { latch.countDown(); }
            @Override public void onError(ApiError failure) { error.set(failure); latch.countDown(); }
        }));
        assertTrue("Timed out waiting for auth fixture", latch.await(20, TimeUnit.SECONDS));
        assertNull(error.get() == null ? "" : error.get().code, error.get());
    }

    private void capture(String name) {
        AuthScreenshot.capture(app, name);
    }

    private static void waitForOrientation(ActivityScenario<MainActivity> scenario, int orientation) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        var ready = new AtomicReference<>(false);
        do {
            scenario.onActivity(activity -> ready.set(activity.getResources().getConfiguration().orientation == orientation));
            if (ready.get()) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                return;
            }
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Screen did not rotate");
    }

    private static void fillWord(String value) {
        onView(withId(R.id.ai_word_input)).perform(bringIntoView(), replaceText(value), closeSoftKeyboard());
    }

    private static void tap(int id) {
        onView(withId(id)).perform(click());
    }

    private static void tapScrolled(int id) {
        onView(withId(id)).perform(bringIntoView(), click());
    }

    private static void shown(Matcher<View> matcher) {
        shown(matcher, 7000);
    }

    private static void shown(Matcher<View> matcher, long timeoutMillis) {
        long deadline = SystemClock.elapsedRealtime() + timeoutMillis;
        while (true) {
            try {
                onView(matcher).check(matches(isDisplayed()));
                return;
            } catch (AssertionError | androidx.test.espresso.NoMatchingViewException pending) {
                if (SystemClock.elapsedRealtime() >= deadline) throw pending;
                SystemClock.sleep(100);
            }
        }
    }

    private static ViewAction bringIntoView() {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return withEffectiveVisibility(Visibility.VISIBLE); }
            @Override public String getDescription() { return "bring view into the scroll viewport"; }
            @Override public void perform(UiController controller, View view) {
                var bounds = new Rect();
                view.getDrawingRect(bounds);
                for (var parent = view.getParent(); parent != null; parent = parent.getParent()) {
                    if (parent instanceof NestedScrollView) {
                        var scroll = (NestedScrollView) parent;
                        scroll.offsetDescendantRectToMyCoords(view, bounds);
                        scroll.scrollTo(0, bounds.top - (scroll.getHeight() - bounds.height()) / 2);
                        break;
                    }
                }
                controller.loopMainThreadUntilIdle();
            }
        };
    }
}
