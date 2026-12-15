package stu.edu.vn.improveyoureng;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.ViewModelStore;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.home.*;
import static org.junit.Assert.*;

public class TopicViewModelTest {
    @Before public void mainThread() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable r) { r.run(); }
            @Override public void postToMainThread(Runnable r) { r.run(); }
            @Override public boolean isMainThread() { return true; }
        });
    }
    @After public void reset() { ArchTaskExecutor.getInstance().setDelegate(null); }

    @Test public void homeLoadsOnceThenRetriesAfterError() {
        FakeRepository repo = new FakeRepository();
        HomeViewModel vm = new HomeViewModel(repo);
        assertEquals(ListUiState.Status.LOADING, vm.getState().getValue().status);
        vm.load();
        assertEquals(1, repo.calls);
        repo.topics.onError(new ApiError("SERVICE_UNAVAILABLE", "Thử lại"));
        assertEquals(ListUiState.Status.ERROR, vm.getState().getValue().status);
        assertEquals("SERVICE_UNAVAILABLE", vm.getState().getValue().error.code);
        vm.load();
        assertEquals(2, repo.calls);
        repo.topics.onSuccess(Arrays.asList(new Topic(1, "Đời sống", null, 1)));
        assertEquals(ListUiState.Status.CONTENT, vm.getState().getValue().status);
        assertEquals(1, vm.getState().getValue().items.get(0).id);
    }

    @Test public void detailUsesSelectedIdAndHandlesEmptyAndRetry() {
        FakeRepository repo = new FakeRepository();
        TopicDetailViewModel vm = new TopicDetailViewModel(repo, 3);
        assertEquals(3, repo.topicId);
        assertEquals(ListUiState.Status.LOADING, vm.getState().getValue().status);
        repo.words.onError(new ApiError("NOT_FOUND", "Không tìm thấy"));
        assertEquals(ListUiState.Status.ERROR, vm.getState().getValue().status);
        vm.load();
        repo.words.onSuccess(Collections.emptyList());
        assertEquals(ListUiState.Status.EMPTY, vm.getState().getValue().status);
    }

    @Test public void homeEmptyIsSeparateFromError() {
        FakeRepository repo = new FakeRepository();
        HomeViewModel vm = new HomeViewModel(repo);
        repo.topics.onSuccess(Collections.emptyList());
        assertEquals(ListUiState.Status.EMPTY, vm.getState().getValue().status);
        assertNull(vm.getState().getValue().error);
    }

    @Test public void clearingScreensCancelsPendingRequests() {
        FakeRepository homeRepo = new FakeRepository(), detailRepo = new FakeRepository();
        ViewModelStore store = new ViewModelStore();
        store.put("home", new HomeViewModel(homeRepo));
        store.put("detail", new TopicDetailViewModel(detailRepo, 2));
        store.clear();
        assertTrue(homeRepo.cancelled);
        assertTrue(detailRepo.cancelled);
    }

    @Test public void optionalTranslationAndDescriptionRemainNull() {
        assertNull(new Topic(1, "Chủ đề", null, 1).description);
        assertNull(new Vocabulary(1, 1, "ticket", "/ˈtɪkɪt/", "vé", "A ticket.", null).exampleVi);
    }

    @Test public void rejectsUnpublishedShapeAndInvalidVocabulary() {
        assertThrows(IllegalArgumentException.class, () -> new Topic(1, "Chủ đề", null, 0));
        assertThrows(IllegalArgumentException.class, () -> new Vocabulary(1, 0, "word", "/wɜːd/", "từ", "A word.", null));
        assertThrows(IllegalArgumentException.class, () -> new Vocabulary(1, 1, "word", " ", "từ", "A word.", null));
    }

    static final class FakeRepository implements TopicRepository {
        Callback<Topic> topics;
        Callback<Vocabulary> words;
        int calls;
        long topicId;
        boolean cancelled;
        @Override public Request getTopics(Callback<Topic> callback) {
            calls++; topics = callback; return () -> cancelled = true;
        }
        @Override public Request getVocabulary(long id, Callback<Vocabulary> callback) {
            calls++; topicId = id; words = callback; return () -> cancelled = true;
        }
    }
}
