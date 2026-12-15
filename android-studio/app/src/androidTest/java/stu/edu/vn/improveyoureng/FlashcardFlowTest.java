package stu.edu.vn.improveyoureng;

import android.content.Context;
import android.content.Intent;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.MockTopicRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.flashcard.*;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;
import static org.hamcrest.Matchers.not;
import static stu.edu.vn.improveyoureng.data.repository.MockTopicRepository.Scenario.*;

@RunWith(AndroidJUnit4.class)
public final class FlashcardFlowTest {
    private Context context;
    private TestTopicApplication app;
    private TestTopicApplication.TrackingRepository repository;

    @Before public void prepare() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        app = (TestTopicApplication) context.getApplicationContext();
        use(new MockTopicRepository(SUCCESS, SUCCESS));
    }
    private void use(TopicRepository source) {
        if (repository != null) IdlingRegistry.getInstance().unregister(repository.idle);
        repository = new TestTopicApplication.TrackingRepository(source);
        app.repository = repository;
        IdlingRegistry.getInstance().register(repository.idle);
    }
    @After public void cleanup() { IdlingRegistry.getInstance().unregister(repository.idle); }
    private Intent intro(long topicId) { return FlashcardIntroActivity.intent(context, topicId, "Chủ đề kiểm tra"); }
    private Intent cards(long topicId) { return intro(topicId).setClass(context, FlashcardActivity.class); }
    private void tap(int id) { onView(withId(id)).perform(scrollTo(), click()); }

    static String viewText(int id) {
        AtomicReference<String> text = new AtomicReference<>();
        onView(withId(id)).check((view, missing) -> {
            if (missing != null) throw missing;
            text.set(((android.widget.TextView) view).getText().toString());
        });
        return text.get();
    }

    private Set<String> finishDeck() {
        Set<String> words = new HashSet<>();
        for (int i = 0; i < 6; i++) {
            assertTrue(words.add(viewText(R.id.flashcard_word)));
            if (i == 5) onView(withId(R.id.flashcard_next)).check(matches(withText(R.string.flashcard_finish)));
            tap(R.id.flashcard_next);
        }
        return words;
    }
    private void capture(String name) {
        File directory = new File(AuthScreenshot.directory(app), "flashcard");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        AuthScreenshot.capture(app, "flashcard/" + name);
    }

    @Test public void wholeFlowFinishesReplaysAndReturnsToExistingTopic() {
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Đời sống hằng ngày")).perform(click());
            onView(withId(R.id.open_flashcards)).perform(click());
            onView(withId(R.id.flashcard_count)).check(matches(withText("6 thẻ, một bước tiến")));
            capture("intro");
            tap(R.id.flashcard_start);
            String front = viewText(R.id.flashcard_word);
            onView(withId(R.id.flashcard_previous)).check(matches(not(isEnabled())));
            capture("front");
            tap(R.id.flashcard_flip);
            onView(withId(R.id.flashcard_face)).check(matches(withText(R.string.flashcard_back)));
            capture("back");
            tap(R.id.flashcard_flip);
            onView(withId(R.id.flashcard_word)).check(matches(withText(front)));
            assertEquals(Set.of("achieve", "confident", "habit", "practice", "improve", "goal"), finishDeck());
            onView(withId(R.id.flashcard_result_count)).check(matches(withText("6 / 6")));
            capture("result");
            tap(R.id.flashcard_again);
            assertEquals(Set.of("achieve", "confident", "habit", "practice", "improve", "goal"), finishDeck());
            tap(R.id.flashcard_to_topic);
            onView(withId(R.id.detail_name)).check(matches(withText("Đời sống hằng ngày")));
            pressBack();
            onView(withId(R.id.topic_list)).check(matches(isDisplayed()));
            assertEquals(1, repository.topicCalls);
            assertEquals(4, repository.vocabularyCalls);
        }
    }

    @Test public void recreationKeepsFaceAndPositionAndMovementResetsFace() {
        try (ActivityScenario<FlashcardActivity> cards = ActivityScenario.launch(cards(2))) {
            String first = viewText(R.id.flashcard_word);
            tap(R.id.flashcard_next); tap(R.id.flashcard_flip);
            String[] meaning = new String[1];
            FlashcardViewModel[] original = new FlashcardViewModel[1];
            cards.onActivity(activity -> {
                original[0] = new ViewModelProvider(activity).get(FlashcardViewModel.class);
                meaning[0] = ((android.widget.TextView) activity.findViewById(R.id.flashcard_word)).getText().toString();
            });
            cards.recreate();
            onView(withId(R.id.flashcard_word)).check(matches(withText(meaning[0])));
            cards.onActivity(activity -> assertSame(original[0], new ViewModelProvider(activity).get(FlashcardViewModel.class)));
            onView(withId(R.id.flashcard_progress)).check(matches(withText("2 / 6 · Chủ đề kiểm tra")));
            assertEquals(1, repository.vocabularyCalls);
            tap(R.id.flashcard_previous);
            onView(withId(R.id.flashcard_word)).check(matches(withText(first)));
            onView(withId(R.id.flashcard_face)).check(matches(withText(R.string.flashcard_front)));
        }
    }

    @Test public void backAbandonsSessionAndResultBackDoesNotReopenFinishedCards() {
        try (ActivityScenario<FlashcardIntroActivity> intro = ActivityScenario.launch(intro(3))) {
            tap(R.id.flashcard_start); tap(R.id.flashcard_next);
            pressBack();
            onView(withId(R.id.flashcard_start)).check(matches(isDisplayed()));
            tap(R.id.flashcard_start);
            seekCard("ticket");
            tap(R.id.flashcard_flip);
            onView(withId(R.id.flashcard_translation)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            tap(R.id.flashcard_flip);
            for (int i = 0; i < 5 && !viewText(R.id.flashcard_next).equals(context.getString(R.string.flashcard_finish)); i++) tap(R.id.flashcard_next);
            tap(R.id.flashcard_next);
            pressBack();
            onView(withId(R.id.flashcard_start)).check(matches(isDisplayed()));
        }
    }

    static void seekCard(String word) {
        String finish = InstrumentationRegistry.getInstrumentation().getTargetContext().getString(R.string.flashcard_finish);
        while (!word.equals(viewText(R.id.flashcard_word)) && !finish.equals(viewText(R.id.flashcard_next))) {
            onView(withId(R.id.flashcard_next)).perform(scrollTo(), click());
        }
        onView(withId(R.id.flashcard_word)).check(matches(withText(word)));
    }

    @Test public void introAndCardsRetryAfterErrorAndKeepTopic() {
        use(new MockTopicRepository(SUCCESS, ERROR_ONCE));
        try (ActivityScenario<FlashcardIntroActivity> intro = ActivityScenario.launch(intro(2))) {
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
            capture("intro-error");
            onView(withId(R.id.flashcard_start)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            intro.recreate(); tap(R.id.retry_button);
            onView(withId(R.id.flashcard_count)).check(matches(withText("6 thẻ, một bước tiến")));
        }
        use(new MockTopicRepository(SUCCESS, ERROR_ONCE));
        try (ActivityScenario<FlashcardActivity> cards = ActivityScenario.launch(cards(2))) {
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
            capture("cards-error");
            cards.recreate(); tap(R.id.retry_button);
            assertTrue(Set.of("software", "hardware", "database", "network", "developer", "device").contains(viewText(R.id.flashcard_word)));
            assertEquals(2, repository.vocabularyCalls);
        }
    }

    @Test public void emptyAndUnknownTopicDoNotAllowStartingOrFinishing() {
        use(new MockTopicRepository(SUCCESS, EMPTY));
        try (ActivityScenario<FlashcardIntroActivity> intro = ActivityScenario.launch(intro(1))) {
            onView(withId(R.id.empty_state)).check(matches(isDisplayed()));
            onView(withId(R.id.flashcard_start)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            capture("intro-empty");
        }
        try (ActivityScenario<FlashcardActivity> cards = ActivityScenario.launch(cards(1))) {
            onView(withId(R.id.empty_state)).check(matches(isDisplayed()));
            onView(withId(R.id.flashcard_next)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            capture("cards-empty");
        }
        use(new MockTopicRepository(SUCCESS, SUCCESS));
        for (long id : new long[]{0, 999}) {
            try (ActivityScenario<FlashcardActivity> cards = ActivityScenario.launch(cards(id))) {
                onView(withId(R.id.error_state)).check(matches(isDisplayed()));
                onView(withId(R.id.flashcard_next)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            }
        }
    }

    @Test public void singleCardAndRepeatedFinishProduceOneResult() {
        use(new TopicRepository() {
            @Override public Request getTopics(Callback<stu.edu.vn.improveyoureng.data.model.Topic> callback) {
                throw new AssertionError("Không tải chủ đề");
            }
            @Override public Request getVocabulary(long id, Callback<Vocabulary> callback) {
                android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
                Runnable reply = () -> callback.onSuccess(Collections.singletonList(
                        new Vocabulary(1, 1, "ticket", "/ˈtɪkɪt/", "vé", "A ticket.", null)));
                handler.post(reply);
                return () -> handler.removeCallbacks(reply);
            }
        });
        try (ActivityScenario<FlashcardIntroActivity> intro = ActivityScenario.launch(intro(1))) {
            tap(R.id.flashcard_start);
            onView(withId(R.id.flashcard_next)).perform(scrollTo());
            onView(withId(R.id.flashcard_next)).perform(new androidx.test.espresso.ViewAction() {
                @Override public org.hamcrest.Matcher<android.view.View> getConstraints() { return isDisplayed(); }
                @Override public String getDescription() { return "Bấm kết thúc liên tiếp"; }
                @Override public void perform(androidx.test.espresso.UiController controller, android.view.View view) {
                    view.performClick(); view.performClick();
                }
            });
            onView(withId(R.id.flashcard_result_count)).check(matches(withText("1 / 1")));
            pressBack();
            onView(withId(R.id.flashcard_start)).check(matches(isDisplayed()));
        }
    }

    @Test public void pendingRequestSurvivesRecreationAndShowsLoading() {
        AtomicReference<TopicRepository.Callback<Vocabulary>> reply = new AtomicReference<>();
        use(new TopicRepository() {
            @Override public Request getTopics(Callback<stu.edu.vn.improveyoureng.data.model.Topic> callback) {
                throw new AssertionError("Không tải chủ đề");
            }
            @Override public Request getVocabulary(long id, Callback<Vocabulary> callback) {
                reply.set(callback);
                return () -> reply.set(null);
            }
        });
        IdlingRegistry.getInstance().unregister(repository.idle);
        try (ActivityScenario<FlashcardActivity> cards = ActivityScenario.launch(cards(1))) {
            cards.onActivity(activity -> assertTrue(activity.findViewById(R.id.loading_state).isShown()));
            capture("loading");
            cards.recreate();
            assertEquals(1, repository.vocabularyCalls);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> reply.get().onSuccess(Collections.singletonList(
                    new Vocabulary(1, 1, "ticket", "/ˈtɪkɪt/", "vé", "A ticket.", null))));
            onView(withId(R.id.flashcard_word)).check(matches(withText("ticket")));
        }
    }
}
