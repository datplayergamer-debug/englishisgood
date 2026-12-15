package stu.edu.vn.improveyoureng;

import android.os.Looper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class NotebookRepositoryTest {
    interface Call { TopicRepository.Request run(TopicRepository.Callback<Vocabulary> callback); }
    private List<Vocabulary> success(Call call) throws Exception {
        CountDownLatch done=new CountDownLatch(1);AtomicReference<List<Vocabulary>> result=new AtomicReference<>();
        AtomicReference<ApiError> error=new AtomicReference<>();
        call.run(new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> items) {
                assertEquals(Looper.getMainLooper(),Looper.myLooper());result.set(items);done.countDown();
            }
            @Override public void onError(ApiError value) { error.set(value);done.countDown(); }
        });
        assertNull(result.get());assertTrue(done.await(3,TimeUnit.SECONDS));assertNull(error.get());return result.get();
    }
    private String error(Call call) throws Exception {
        CountDownLatch done=new CountDownLatch(1);AtomicReference<ApiError> result=new AtomicReference<>();
        call.run(new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> items) { done.countDown(); }
            @Override public void onError(ApiError value) { result.set(value);done.countDown(); }
        });
        assertTrue(done.await(3,TimeUnit.SECONDS));assertNotNull(result.get());return result.get().code;
    }
    private Vocabulary word(long id) { return new Vocabulary(id,1,"word"+id,"/wɜːd/","từ","A word.",null); }
    @Test public void emptyDuplicateOrderSnapshotAndRemovingLast() throws Exception {
        MockNotebookRepository repo=new MockNotebookRepository();
        assertTrue(success(repo::getSavedWords).isEmpty());
        List<Vocabulary> snapshot=success(cb -> repo.save(word(1),cb));
        success(cb -> repo.save(word(2),cb));
        List<Vocabulary> words=success(cb -> repo.save(word(1),cb));
        assertEquals(2,words.size());assertEquals(2,words.get(0).id);assertEquals(1,words.get(1).id);
        assertEquals(1,snapshot.size());
        assertThrows(UnsupportedOperationException.class,() -> words.clear());
        assertEquals(2,success(cb -> repo.remove(999,cb)).size());
        success(cb -> repo.remove(1,cb));assertTrue(success(cb -> repo.remove(2,cb)).isEmpty());
    }
    @Test public void errorsDoNotMutateAndReadRetryWorks() throws Exception {
        MockNotebookRepository repo=new MockNotebookRepository(true,true);
        assertEquals("SERVICE_UNAVAILABLE",error(repo::getSavedWords));
        assertEquals("SERVICE_UNAVAILABLE",error(cb -> repo.save(word(1),cb)));
        assertTrue(success(repo::getSavedWords).isEmpty());
        assertEquals("VALIDATION_ERROR",error(cb -> repo.save(null,cb)));
        assertEquals("VALIDATION_ERROR",error(cb -> repo.remove(0,cb)));
        assertEquals(1,success(cb -> repo.save(word(1),cb)).size());
    }
    @Test public void cancellingAcknowledgementDoesNotUndoAcceptedWrite() throws Exception {
        MockNotebookRepository repo=new MockNotebookRepository();CountDownLatch callback=new CountDownLatch(1);
        TopicRepository.Request request=repo.save(word(1),new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> items) { callback.countDown(); }
            @Override public void onError(ApiError error) { callback.countDown(); }
        });
        request.cancel();assertEquals(1,success(repo::getSavedWords).size());
        assertEquals(1,callback.getCount());
    }
}
