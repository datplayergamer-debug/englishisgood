package stu.edu.vn.improveyoureng;

import android.os.Looper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class TopicRepositoryTest {
    interface Load<T> { TopicRepository.Request start(TopicRepository.Callback<T> callback); }
    private <T> List<T> await(Load<T> load) throws Exception {
        AtomicReference<List<T>> items = new AtomicReference<>();
        AtomicReference<ApiError> error = new AtomicReference<>();
        AtomicReference<Looper> callbackLooper = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> load.start(new TopicRepository.Callback<T>() {
            @Override public void onSuccess(List<T> result) {
                items.set(result); callbackLooper.set(Looper.myLooper()); done.countDown();
            }
            @Override public void onError(ApiError result) { error.set(result); done.countDown(); }
        }));
        assertTrue("Repository không trả kết quả", done.await(3, TimeUnit.SECONDS));
        assertNull(error.get());
        assertSame(Looper.getMainLooper(), callbackLooper.get());
        return items.get();
    }

    @Test public void fixtureHasThreePublishedTopicsAndEighteenDistinctValidWords() throws Exception {
        MockTopicRepository repo = new MockTopicRepository();
        List<Topic> topics = await(repo::getTopics);
        assertEquals(3, topics.size());
        Set<Long> ids = new HashSet<>();
        for (Topic topic : topics) {
            List<Vocabulary> words = await(callback -> repo.getVocabulary(topic.id, callback));
            assertEquals(topic.wordCount, words.size());
            for (Vocabulary word : words) {
                assertEquals(topic.id, word.topicId);
                assertTrue(ids.add(word.id));
                assertFalse(word.word.trim().isEmpty());
                assertFalse(word.phonetic.trim().isEmpty());
                assertFalse(word.meaningVi.trim().isEmpty());
                assertFalse(word.exampleEn.trim().isEmpty());
            }
            assertThrows(UnsupportedOperationException.class, words::clear);
        }
        assertEquals(18, ids.size());
    }

    @Test public void cancellationPreventsCallback() throws Exception {
        MockTopicRepository repo = new MockTopicRepository();
        CountDownLatch result = new CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> repo.getTopics(new TopicRepository.Callback<Topic>() {
            @Override public void onSuccess(List<Topic> items) { result.countDown(); }
            @Override public void onError(ApiError error) { result.countDown(); }
        }).cancel());
        assertFalse(result.await(700, TimeUnit.MILLISECONDS));
    }
}
