package stu.edu.vn.improveyoureng;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import com.google.android.material.appbar.AppBarLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.repository.MockTopicRepository;
import stu.edu.vn.improveyoureng.ui.home.*;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;
import static stu.edu.vn.improveyoureng.data.repository.MockTopicRepository.Scenario.*;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class TopicFlowTest {
    private TestTopicApplication app;
    private TestTopicApplication.TrackingRepository repository;
    private Context context;

    @Before public void prepare() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        app = (TestTopicApplication) context.getApplicationContext();
        use(SUCCESS, SUCCESS);
    }
    private void use(MockTopicRepository.Scenario home, MockTopicRepository.Scenario detail) {
        if (repository != null) IdlingRegistry.getInstance().unregister(repository.idle);
        repository = new TestTopicApplication.TrackingRepository(new MockTopicRepository(home, detail));
        app.repository = repository;
        IdlingRegistry.getInstance().register(repository.idle);
    }
    @After public void cleanup() { IdlingRegistry.getInstance().unregister(repository.idle); }
    private Intent detail(long id) {
        return TopicDetailActivity.intent(context, new Topic(id, "Chủ đề kiểm tra", null, 6));
    }

    private void capture(String name) {
        File directory = new File(app.getExternalFilesDir(null), "evidence");
        directory.mkdirs();
        Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } catch (Exception error) { throw new AssertionError(error); }
        finally { bitmap.recycle(); }
    }

    @Test public void opensEachTopicsOwnWordsAndBackWorks() {
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
            capture("home");
            onView(withText("Đời sống hằng ngày")).perform(click());
            onView(withText("achieve")).check(matches(isDisplayed()));
            onView(withId(R.id.back_button)).perform(click());
            onView(withText("Công nghệ thông tin")).perform(click());
            onView(withText("software")).check(matches(isDisplayed()));
            capture("topic-technology");
            pressBack();
            onView(withText("Du lịch và khám phá")).perform(click());
            onView(withText("journey")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.topic_list)).check(matches(isDisplayed()));
            assertEquals(1, repository.topicCalls);
            assertEquals(3, repository.vocabularyCalls);
        }
    }

    @Test public void homeErrorRetriesAndRecreationKeepsData() {
        use(ERROR_ONCE, SUCCESS);
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
            capture("home-error");
            home.recreate();
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
            assertEquals(1, repository.topicCalls);
            onView(withId(R.id.retry_button)).perform(click());
            onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
            home.recreate();
            onView(withText("Đời sống hằng ngày")).check(matches(isDisplayed()));
            assertEquals(2, repository.topicCalls);
        }
    }

    @Test public void detailErrorRetriesWithoutLosingTopic() {
        use(SUCCESS, ERROR_ONCE);
        try (ActivityScenario<TopicDetailActivity> detail = ActivityScenario.launch(detail(2))) {
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
            detail.recreate();
            onView(withId(R.id.retry_button)).perform(click());
            onView(withText("software")).check(matches(isDisplayed()));
            capture("detail-retry-success");
            assertEquals(2, repository.vocabularyCalls);
        }
    }

    @Test public void homeEmpty() {
        use(EMPTY, SUCCESS);
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.empty_state)).check(matches(withText(R.string.empty_topics)));
            onView(withId(R.id.empty_state)).check(matches(isDisplayed()));
            onView(withId(R.id.retry_button)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            capture("home-empty");
        }
    }

    @Test public void detailEmpty() {
        use(SUCCESS, EMPTY);
        try (ActivityScenario<TopicDetailActivity> detail = ActivityScenario.launch(detail(1))) {
            onView(withId(R.id.empty_state)).check(matches(withText(R.string.empty_vocabulary)));
            onView(withId(R.id.empty_state)).check(matches(isDisplayed()));
            onView(withId(R.id.detail_count)).check(matches(withText("0 từ vựng")));
            AuthScreenshot.capture(app, "detail-empty");
        }
    }

    @Test public void recreationKeepsViewModelAndListPosition() {
        try (ActivityScenario<TopicDetailActivity> detail = ActivityScenario.launch(detail(3))) {
            onView(withText("journey")).check(matches(isDisplayed()));
            TopicDetailViewModel[] original = new TopicDetailViewModel[1];
            int[] position = new int[1];
            detail.onActivity(activity -> {
                original[0] = new ViewModelProvider(activity).get(TopicDetailViewModel.class);
                RecyclerView list = activity.findViewById(R.id.vocabulary_list);
                ((AppBarLayout) activity.findViewById(R.id.detail_app_bar)).setExpanded(false, false);
                list.scrollToPosition(5);
            });
            onView(withText("ticket")).check(matches(isDisplayed()));
            detail.onActivity(activity -> position[0] = ((LinearLayoutManager)
                    ((RecyclerView) activity.findViewById(R.id.vocabulary_list)).getLayoutManager()).findFirstVisibleItemPosition());
            detail.recreate();
            onView(withText("ticket")).check(matches(isDisplayed()));
            detail.onActivity(activity -> {
                assertSame(original[0], new ViewModelProvider(activity).get(TopicDetailViewModel.class));
                RecyclerView list = activity.findViewById(R.id.vocabulary_list);
                assertEquals(position[0], ((LinearLayoutManager) list.getLayoutManager()).findFirstVisibleItemPosition());
            });
            assertEquals(1, repository.vocabularyCalls);
        }
    }

    @Test public void loadingSurvivesRecreationWithoutDuplicateRequest() {
        AtomicReference<TopicRepository.Callback<Topic>> pending = new AtomicReference<>();
        IdlingRegistry.getInstance().unregister(repository.idle);
        repository = new TestTopicApplication.TrackingRepository(new TopicRepository() {
            @Override public Request getTopics(Callback<Topic> callback) {
                pending.set(callback);
                return () -> pending.set(null);
            }
            @Override public Request getVocabulary(long id, Callback<Vocabulary> callback) {
                throw new AssertionError("Màn chủ đề chưa yêu cầu từ vựng");
            }
        });
        app.repository = repository;
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> assertTrue(activity.findViewById(R.id.loading_state).isShown()));
            capture("home-loading");
            home.recreate();
            home.onActivity(activity -> assertTrue(activity.findViewById(R.id.loading_state).isShown()));
            assertEquals(1, repository.topicCalls);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> pending.get().onSuccess(
                    Collections.singletonList(new Topic(1, "Chủ đề chờ", null, 1))));
            onView(withText("Chủ đề chờ")).check(matches(isDisplayed()));
        }
    }

    @Test public void unknownTopicDisplaysErrorInsteadOfEmpty() {
        try (ActivityScenario<TopicDetailActivity> detail = ActivityScenario.launch(detail(999))) {
            onView(withId(R.id.error_message)).check(matches(withText("Chủ đề không tồn tại hoặc chưa được xuất bản.")));
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
        }
    }
}
