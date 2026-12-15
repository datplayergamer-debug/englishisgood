package stu.edu.vn.improveyoureng;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import stu.edu.vn.improveyoureng.ui.flashcard.*;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;
import stu.edu.vn.improveyoureng.ui.notebook.*;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class NotebookFlowTest {
    private Context context;
    private TestTopicApplication app;
    private TestTopicApplication.TrackingRepository topics;
    private TestTopicApplication.TrackingNotebook notebook;
    private final List<String> spoken = new ArrayList<>();
    private boolean voiceAvailable = true;
    @Before public void prepare() {
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();app=(TestTopicApplication)context.getApplicationContext();
        topics=new TestTopicApplication.TrackingRepository(new MockTopicRepository());app.repository=topics;
        IdlingRegistry.getInstance().register(topics.idle);use(new MockNotebookRepository());
        app.ttsEngineFactory=callbacks -> {
            new Handler(Looper.getMainLooper()).post(() -> callbacks.onInit(true));
            return new TtsHelper.Engine() {
                @Override public boolean prepareEnglish() { return voiceAvailable; }
                @Override public boolean speak(String word,String id) {
                    spoken.add(word);new Handler(Looper.getMainLooper()).post(() -> callbacks.onDone(id));return true;
                }
                @Override public boolean stop() { return true; }
                @Override public void shutdown() {}
            };
        };
    }
    private void use(NotebookRepository source) {
        if(notebook!=null)IdlingRegistry.getInstance().unregister(notebook.idle);
        notebook=new TestTopicApplication.TrackingNotebook(source);app.notebookRepository=notebook;
        IdlingRegistry.getInstance().register(notebook.idle);
    }
    @After public void cleanup() {
        IdlingRegistry.getInstance().unregister(topics.idle,notebook.idle);app.notebookRepository=null;app.ttsEngineFactory=null;
    }
    private void tap(int id) { onView(withId(id)).perform(scrollTo(),click()); }
    private void openFirstTopic() { onView(withText("Đời sống hằng ngày")).perform(click()); }
    private void tabNotebook() { onView(withId(R.id.nav_notebook)).perform(click()); }
    private Intent detail(long topicId,long wordId) {
        return new Intent(context,WordDetailActivity.class).putExtra("topicId",topicId).putExtra("wordId",wordId);
    }
    private void capture(String name) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        java.util.concurrent.CountDownLatch drawn=new java.util.concurrent.CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> android.view.Choreographer.getInstance().postFrameCallback(
                first -> android.view.Choreographer.getInstance().postFrameCallback(second -> drawn.countDown())));
        try { assertTrue(drawn.await(2,java.util.concurrent.TimeUnit.SECONDS));
            InstrumentationRegistry.getInstrumentation().getUiAutomation().waitForIdle(150,3000);
        } catch(Exception error) { throw new AssertionError(error); }
        File dir=new File(app.getExternalFilesDir(null),"evidence/notebook");assertTrue(dir.isDirectory()||dir.mkdirs());
        Bitmap bitmap=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        try(FileOutputStream output=new FileOutputStream(new File(dir,name+".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,output));
        } catch(Exception error) { throw new AssertionError(error); } finally { bitmap.recycle(); }
    }
    @Test public void saveTwoFromFlashcardsOpenDetailsRemoveAndRestoreLast() {
        try(ActivityScenario<MainActivity> home=ActivityScenario.launch(MainActivity.class)) {
            tabNotebook();onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));capture("empty");
            onView(withId(R.id.notebook_explore)).perform(scrollTo(),click());openFirstTopic();
            onView(withId(R.id.open_flashcards)).perform(click());tap(R.id.flashcard_start);
            String first = FlashcardFlowTest.viewText(R.id.flashcard_word);
            tap(R.id.notebook_save);onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_remove)));
            tap(R.id.flashcard_next);
            String second = FlashcardFlowTest.viewText(R.id.flashcard_word);
            tap(R.id.notebook_save);capture("flashcard-saved");
            pressBack();pressBack();pressBack();tabNotebook();
            onView(withId(R.id.notebook_count)).check(matches(withText("2 từ đã lưu")));
            onView(withText(second)).perform(click());
            onView(withId(R.id.word)).check(matches(withText(second)));tap(R.id.flashcard_speak);
            assertEquals(second,spoken.get(0));capture("detail-saved");
            tap(R.id.notebook_save);onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_save)));
            onView(withId(R.id.word)).check(matches(withText(second)));pressBack();
            onView(withId(R.id.notebook_count)).check(matches(withText("1 từ đã lưu")));
            onView(withText(first)).perform(click());tap(R.id.notebook_save);pressBack();
            onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));
            pressBack();openFirstTopic();onView(withText("achieve")).perform(click());
            tap(R.id.notebook_save);tap(R.id.notebook_save);tap(R.id.notebook_save);
            pressBack();pressBack();tabNotebook();
            onView(withId(R.id.notebook_count)).check(matches(withText("1 từ đã lưu")));capture("one-word");
        }
    }
    @Test public void readAndWriteErrorsRetryWithoutBlockingWordOrMissingTts() {
        use(new MockNotebookRepository(true,true));voiceAvailable=false;
        try(ActivityScenario<MainActivity> home=ActivityScenario.launch(MainActivity.class)) {
            tabNotebook();onView(allOf(withId(R.id.error_state),isDisplayed())).check(matches(isDisplayed()));capture("read-error");
            onView(allOf(withId(R.id.retry_button),isDisplayed())).perform(click());
            onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));pressBack();openFirstTopic();
            onView(withText("achieve")).perform(click());
            onView(withId(R.id.flashcard_tts_status)).check(matches(withText(R.string.tts_unavailable)));
            tap(R.id.notebook_save);
            onView(withId(R.id.notebook_message)).check(matches(withText(containsString("achieve"))));capture("write-error");
            onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_save)));tap(R.id.notebook_save);
            onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_remove)));pressBack();pressBack();tabNotebook();
            onView(withId(R.id.notebook_count)).check(matches(withText("1 từ đã lưu")));
        }
    }
    @Test public void notebookReadErrorOnDetailCanRetryWithoutLosingWord() {
        use(new MockNotebookRepository(true,false));
        try(ActivityScenario<WordDetailActivity> detail=ActivityScenario.launch(detail(1,101))) {
            onView(withId(R.id.word)).check(matches(withText("achieve")));
            onView(withId(R.id.notebook_save)).check(matches(not(isEnabled())));
            onView(withId(R.id.notebook_retry)).perform(scrollTo(),click());
            onView(withId(R.id.notebook_save)).check(matches(isEnabled()));tap(R.id.notebook_save);
            onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_remove)));
            assertEquals(1,topics.vocabularyCalls);
        }
    }
    @Test public void changingCardAndRecreatingDuringSaveNeverSavesNextWord() {
        HeldNotebook held=new HeldNotebook();use(held);
        try(ActivityScenario<FlashcardActivity> cards=ActivityScenario.launch(FlashcardIntroActivity.intent(context,1,"Đời sống").setClass(context,FlashcardActivity.class))) {
            onView(withId(R.id.notebook_save)).check(matches(isEnabled()));
            IdlingRegistry.getInstance().unregister(notebook.idle);
            String first = FlashcardFlowTest.viewText(R.id.flashcard_word);
            tap(R.id.notebook_save);onView(withId(R.id.notebook_save)).check(matches(not(isEnabled())));
            tap(R.id.flashcard_next);
            String second = FlashcardFlowTest.viewText(R.id.flashcard_word);
            cards.recreate();
            assertNotEquals(first, second);
            onView(withId(R.id.flashcard_word)).check(matches(withText(second)));
            onView(withId(R.id.notebook_save)).check(matches(not(isEnabled())));
            cards.onActivity(activity -> held.ack.onSuccess(Collections.singletonList(held.saved)));
            onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_save)));
            assertEquals(first,held.saved.word);assertEquals(1,held.writes);
            tap(R.id.flashcard_previous);onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_remove)));
        }
    }
    @Test public void selectedTabSurvivesRecreationAndHomeIsNotReloaded() {
        try(ActivityScenario<MainActivity> home=ActivityScenario.launch(MainActivity.class)) {
            tabNotebook();
            home.onActivity(activity -> ((com.google.android.material.appbar.AppBarLayout)
                    activity.findViewById(R.id.notebook_app_bar)).setExpanded(false,false));
            onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));
            home.recreate();onView(withText(R.string.notebook_empty)).check(matches(isDisplayed()));
            home.onActivity(activity -> {
                assertEquals(R.id.nav_notebook,((BottomNavigationView)activity.findViewById(R.id.main_navigation)).getSelectedItemId());
                assertEquals(2,activity.getSupportFragmentManager().getFragments().size());
                assertTrue(activity.findViewById(R.id.notebook_app_bar).getTop()<0);
            });
            tabNotebook();pressBack();onView(withId(R.id.topic_list)).check(matches(isDisplayed()));assertEquals(1,topics.topicCalls);
        }
    }
    @Test public void detailHandlesNullTranslationInvalidIdsAndKeepsWordOnRecreate() {
        try(ActivityScenario<WordDetailActivity> detail=ActivityScenario.launch(detail(3,306))) {
            onView(withId(R.id.word)).check(matches(withText("ticket")));
            onView(withId(R.id.example_vi)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            WordDetailViewModel[] original=new WordDetailViewModel[1];
            detail.onActivity(activity -> original[0]=new ViewModelProvider(activity).get(WordDetailViewModel.class));
            tap(R.id.notebook_save);detail.recreate();
            onView(withId(R.id.notebook_save)).check(matches(withText(R.string.notebook_remove)));
            detail.onActivity(activity -> assertSame(original[0],new ViewModelProvider(activity).get(WordDetailViewModel.class)));
            assertEquals(1,topics.vocabularyCalls);tap(R.id.notebook_save);
            onView(withId(R.id.word)).check(matches(withText("ticket")));tap(R.id.notebook_save);
        }
        for(long wordId:new long[]{0,999})try(ActivityScenario<WordDetailActivity> detail=ActivityScenario.launch(detail(1,wordId))) {
            onView(withId(R.id.error_state)).check(matches(isDisplayed()));
            onView(withId(R.id.word_detail_content)).check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }
    private static final class HeldNotebook implements NotebookRepository {
        Vocabulary saved;int writes;TopicRepository.Callback<Vocabulary> ack;
        @Override public TopicRepository.Request getSavedWords(TopicRepository.Callback<Vocabulary> callback) {
            Handler handler=new Handler(Looper.getMainLooper());Runnable reply=() -> callback.onSuccess(Collections.emptyList());handler.post(reply);
            return () -> handler.removeCallbacks(reply);
        }
        @Override public TopicRepository.Request save(Vocabulary word,TopicRepository.Callback<Vocabulary> callback) {
            saved=word;writes++;ack=callback;return () -> {};
        }
        @Override public TopicRepository.Request remove(long id,TopicRepository.Callback<Vocabulary> callback) { throw new AssertionError("Not removing"); }
    }
}
