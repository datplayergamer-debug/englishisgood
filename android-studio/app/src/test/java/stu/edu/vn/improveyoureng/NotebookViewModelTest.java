package stu.edu.vn.improveyoureng;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.ViewModelStore;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;
import stu.edu.vn.improveyoureng.ui.notebook.*;
import static org.junit.Assert.*;

public final class NotebookViewModelTest {
    @Before public void mainThread() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable task) { task.run(); }
            @Override public void postToMainThread(Runnable task) { task.run(); }
            @Override public boolean isMainThread() { return true; }
        });
    }
    @After public void reset() { ArchTaskExecutor.getInstance().setDelegate(null); }
    private Vocabulary word(long id) { return new Vocabulary(id, 1, "word"+id, "/wɜːd/", "từ", "A word.", null); }

    @Test public void emptyAndErrorAreDifferentAndRetryDoesNotDuplicatePendingLoad() {
        FakeNotebook repo = new FakeNotebook(); NotebookViewModel model = new NotebookViewModel(repo);
        model.refresh(); assertEquals(1, repo.reads);
        model.setSaved(word(1), true); assertEquals(0, repo.writes);
        repo.read.onError(new ApiError("SERVICE_UNAVAILABLE", "Thử lại"));
        assertEquals(ListUiState.Status.ERROR, model.getState().getValue().data.status);
        model.refresh(); repo.read.onSuccess(Collections.emptyList());
        assertEquals(ListUiState.Status.EMPTY, model.getState().getValue().data.status);
        assertFalse(model.isSaved(1));
    }
    @Test public void pendingMutationKeepsItsWordAndFailureRetainsPreviousData() {
        FakeNotebook repo = new FakeNotebook(); NotebookViewModel model = new NotebookViewModel(repo);
        Vocabulary first = word(1), second = word(2);
        repo.read.onSuccess(Collections.emptyList());
        model.setSaved(first, true); model.setSaved(second, true); model.refresh();
        assertEquals(1, repo.writes); assertEquals(1, repo.reads);
        assertEquals(1, repo.saved.id); assertEquals(1, model.getState().getValue().operationWord.id);
        repo.write.onError(new ApiError("SERVICE_UNAVAILABLE", "Thử lại"));
        assertFalse(model.getState().getValue().saving); assertFalse(model.isSaved(1));
        assertEquals(1, model.getState().getValue().operationWord.id);
        model.setSaved(first, true); repo.write.onSuccess(Collections.singletonList(first));
        assertTrue(model.isSaved(1)); assertFalse(model.isSaved(2));
        model.setSaved(first, false); assertEquals(1, repo.removed);
        repo.write.onSuccess(Collections.emptyList()); assertFalse(model.isSaved(1));
    }
    @Test public void unconfirmedWriteRequiresReloadBeforeAnotherToggle() {
        FakeNotebook repo = new FakeNotebook();
        NotebookViewModel model = new NotebookViewModel(repo);
        Vocabulary first = word(1);
        repo.read.onSuccess(Collections.emptyList());
        model.setSaved(first, true);
        repo.write.onError(new ApiError(NotebookRepository.RELOAD_REQUIRED, "Tải lại sổ tay"));
        assertEquals(ListUiState.Status.ERROR, model.getState().getValue().data.status);
        model.setSaved(first, true);
        assertEquals(1, repo.writes);
        model.refresh();
        repo.read.onSuccess(Collections.singletonList(first));
        assertTrue(model.isSaved(first.id));
    }
    @Test public void refreshReflectsChangesFromAnotherScreenAndClearingRejectsLateCallbacks() {
        FakeNotebook repo = new FakeNotebook(); NotebookViewModel model = new NotebookViewModel(repo);
        repo.read.onSuccess(Collections.singletonList(word(1))); assertTrue(model.isSaved(1));
        model.refresh(); repo.read.onSuccess(Collections.emptyList()); assertFalse(model.isSaved(1));
        model.setSaved(word(2), true);
        ViewModelStore store = new ViewModelStore();store.put("notebook", model);store.clear();
        NotebookViewModel.State last = model.getState().getValue();
        repo.write.onSuccess(Collections.singletonList(word(2)));repo.read.onError(new ApiError("late","late"));
        assertSame(last, model.getState().getValue());assertTrue(repo.readCancelled);assertTrue(repo.writeCancelled);
    }
    @Test public void detailResolvesByBothIdsAndIgnoresLateResults() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        WordDetailViewModel detail = new WordDetailViewModel(repo, 1, 2);
        repo.words.onSuccess(Arrays.asList(word(1), word(2)));
        assertEquals(2, detail.getState().getValue().items.get(0).id);
        assertEquals(1, repo.topicId);
        ViewModelStore store=new ViewModelStore();store.put("detail",detail);store.clear();
        ListUiState<Vocabulary> last=detail.getState().getValue();
        repo.words.onError(new ApiError("late","late"));assertSame(last,detail.getState().getValue());assertTrue(repo.cancelled);
    }
    @Test public void detailRejectsMissingOrWrongTopicAndCanRetry() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        WordDetailViewModel detail = new WordDetailViewModel(repo, 2, 1);
        repo.words.onSuccess(Collections.singletonList(word(1)));
        assertEquals("NOT_FOUND", detail.getState().getValue().error.code);
        detail.load(); repo.words.onError(new ApiError("SERVICE_UNAVAILABLE", "Thử lại"));
        assertEquals("SERVICE_UNAVAILABLE", detail.getState().getValue().error.code);
        WordDetailViewModel invalid = new WordDetailViewModel(repo, 1, 0);
        assertEquals("VALIDATION_ERROR",invalid.getState().getValue().error.code);
    }
    static final class FakeNotebook implements NotebookRepository {
        TopicRepository.Callback<Vocabulary> read, write;
        int reads,writes; long removed;Vocabulary saved;boolean readCancelled,writeCancelled;
        @Override public TopicRepository.Request getSavedWords(TopicRepository.Callback<Vocabulary> callback) {
            reads++;read=callback;return () -> readCancelled=true;
        }
        @Override public TopicRepository.Request save(Vocabulary word,TopicRepository.Callback<Vocabulary> callback) {
            writes++;saved=word;write=callback;return () -> writeCancelled=true;
        }
        @Override public TopicRepository.Request remove(long id,TopicRepository.Callback<Vocabulary> callback) {
            writes++;removed=id;write=callback;return () -> writeCancelled=true;
        }
    }
}
