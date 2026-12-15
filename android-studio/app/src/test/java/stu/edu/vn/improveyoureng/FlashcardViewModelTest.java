package stu.edu.vn.improveyoureng;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.ViewModelStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.ui.flashcard.FlashcardViewModel;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;
import static org.junit.Assert.*;

public final class FlashcardViewModelTest {
    @Before public void mainThread() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable task) { task.run(); }
            @Override public void postToMainThread(Runnable task) { task.run(); }
            @Override public boolean isMainThread() { return true; }
        });
    }
    @After public void reset() { ArchTaskExecutor.getInstance().setDelegate(null); }
    private Vocabulary word(long id) {
        return new Vocabulary(id, 2, "word" + id, "/wɜːd/", "từ", "A word.", null);
    }

    @Test public void loadingUsesTopicOnceAndIgnoresStudyActions() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        FlashcardViewModel model = new FlashcardViewModel(repo, 2);
        model.load(); model.flip(); model.previous(); model.next();
        assertEquals(2, repo.topicId);
        assertEquals(1, repo.calls);
        assertEquals(ListUiState.Status.LOADING, model.getState().getValue().data.status);
        assertFalse(model.getState().getValue().completed);
    }

    @Test public void errorCanRetryAndClearingCancelsRequest() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        FlashcardViewModel model = new FlashcardViewModel(repo, 2);
        repo.words.onError(new ApiError("SERVICE_UNAVAILABLE", "Thử lại"));
        model.next(); model.flip();
        assertEquals("SERVICE_UNAVAILABLE", model.getState().getValue().data.error.code);
        model.load();
        assertEquals(2, repo.calls);
        repo.words.onSuccess(Collections.singletonList(word(1)));
        assertEquals(ListUiState.Status.CONTENT, model.getState().getValue().data.status);
        ViewModelStore store = new ViewModelStore();
        store.put("flashcard", model);
        store.clear();
        assertTrue(repo.cancelled);
    }

    @Test public void emptyNeverBecomesCompleted() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        FlashcardViewModel model = new FlashcardViewModel(repo, 2);
        repo.words.onSuccess(Collections.emptyList());
        model.flip(); model.previous(); model.next();
        assertEquals(ListUiState.Status.EMPTY, model.getState().getValue().data.status);
        assertFalse(model.getState().getValue().completed);
    }

    @Test public void flippingAndMovingRespectBoundsAndFinishOnlyAtEnd() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        FlashcardViewModel model = new FlashcardViewModel(repo, 2);
        repo.words.onSuccess(Arrays.asList(word(1), word(2)));
        model.previous();
        assertEquals(0, model.getState().getValue().index);
        model.flip();
        assertTrue(model.getState().getValue().back);
        model.flip();
        assertFalse(model.getState().getValue().back);
        model.flip(); model.next();
        assertEquals(1, model.getState().getValue().index);
        assertFalse(model.getState().getValue().back);
        assertFalse(model.getState().getValue().completed);
        model.flip(); model.previous();
        assertEquals(0, model.getState().getValue().index);
        assertFalse(model.getState().getValue().back);
        model.next(); model.next();
        FlashcardViewModel.State finished = model.getState().getValue();
        assertTrue(finished.completed);
        assertEquals(1, finished.index);
        model.next(); model.previous(); model.flip(); model.load();
        assertSame(finished, model.getState().getValue());
        assertEquals(1, repo.calls);
    }

    @Test public void singleWordCanFinishAndSessionKeepsItsSnapshot() {
        TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
        FlashcardViewModel model = new FlashcardViewModel(repo, 2);
        ArrayList<Vocabulary> words = new ArrayList<>(Collections.singletonList(word(1)));
        repo.words.onSuccess(words);
        words.clear();
        assertEquals(1, model.getState().getValue().data.items.size());
        assertNull(model.getState().getValue().data.items.get(0).exampleVi);
        model.next();
        assertTrue(model.getState().getValue().completed);
        assertEquals(0, model.getState().getValue().index);
    }

    @Test public void eachNewSessionMixesTheWholeDeckOnce() {
        List<Vocabulary> words = List.of(word(1), word(2), word(3), word(4));
        Set<List<Vocabulary>> orders = new HashSet<>();
        for (int run = 0; run < 12; run++) {
            TopicViewModelTest.FakeRepository repo = new TopicViewModelTest.FakeRepository();
            FlashcardViewModel model = new FlashcardViewModel(repo, 2);
            repo.words.onSuccess(words);
            List<Vocabulary> deck = model.getState().getValue().data.items;
            assertEquals(words.size(), deck.size());
            assertEquals(new HashSet<>(words), new HashSet<>(deck));
            orders.add(deck);
            model.next();
            model.flip();
            model.previous();
            assertSame(deck, model.getState().getValue().data.items);
        }
        assertTrue(orders.size() > 1);
    }
}
