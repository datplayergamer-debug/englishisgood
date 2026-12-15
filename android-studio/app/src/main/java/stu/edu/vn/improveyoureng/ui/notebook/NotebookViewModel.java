package stu.edu.vn.improveyoureng.ui.notebook;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.NotebookRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

public final class NotebookViewModel extends ViewModel {
    public static final class State {
        public final ListUiState<Vocabulary> data;
        public final boolean saving;
        public final ApiError writeError;
        public final Vocabulary operationWord;
        private State(ListUiState<Vocabulary> data, boolean saving, ApiError error, Vocabulary word) {
            this.data = data; this.saving = saving; this.writeError = error; this.operationWord = word;
        }
        public boolean loaded() { return data.status == ListUiState.Status.CONTENT || data.status == ListUiState.Status.EMPTY; }
    }
    private final NotebookRepository repository;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private TopicRepository.Request readRequest, writeRequest;
    private boolean cleared;

    public NotebookViewModel(NotebookRepository repository) { this.repository = repository; refresh(); }
    public LiveData<State> getState() { return state; }
    public boolean isSaved(long wordId) {
        for (Vocabulary word : state.getValue().data.items) if (word.id == wordId) return true;
        return false;
    }
    public void refresh() {
        State previous = state.getValue();
        if (cleared || previous != null && (previous.saving || previous.data.status == ListUiState.Status.LOADING)) return;
        state.setValue(new State(ListUiState.loading(), false, null, null));
        readRequest = repository.getSavedWords(new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> words) {
                if (!cleared) state.setValue(new State(ListUiState.success(words), false, null, null));
            }
            @Override public void onError(ApiError error) {
                if (!cleared) state.setValue(new State(ListUiState.error(error), false, null, null));
            }
        });
    }
    public void setSaved(Vocabulary word, boolean saved) {
        State previous = state.getValue();
        if (cleared || word == null || previous.saving || !previous.loaded()) return;
        state.setValue(new State(previous.data, true, null, word));
        TopicRepository.Callback<Vocabulary> callback = new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> words) {
                if (!cleared) state.setValue(new State(ListUiState.success(words), false, null, null));
            }
            @Override public void onError(ApiError error) {
                if (cleared) return;
                if (NotebookRepository.RELOAD_REQUIRED.equals(error.code)) {
                    state.setValue(new State(ListUiState.error(error), false, null, null));
                } else {
                    state.setValue(new State(previous.data, false, error, word));
                }
            }
        };
        writeRequest = saved ? repository.save(word, callback) : repository.remove(word.id, callback);
    }
    @Override protected void onCleared() {
        cleared = true;
        if (readRequest != null) readRequest.cancel();
        if (writeRequest != null) writeRequest.cancel();
    }
    public static ViewModelProvider.Factory factory(NotebookRepository repository) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                if (!type.isAssignableFrom(NotebookViewModel.class)) throw new IllegalArgumentException("ViewModel không hỗ trợ");
                return type.cast(new NotebookViewModel(repository));
            }
        };
    }
}
