package stu.edu.vn.improveyoureng.ui.notebook;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.Collections;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

public final class WordDetailViewModel extends ViewModel {
    private final TopicRepository repository;
    private final long topicId, wordId;
    private final MutableLiveData<ListUiState<Vocabulary>> state = new MutableLiveData<>();
    private TopicRepository.Request request;
    private boolean cleared;
    public WordDetailViewModel(TopicRepository repository, long topicId, long wordId) {
        this.repository = repository; this.topicId = topicId; this.wordId = wordId; load();
    }
    public LiveData<ListUiState<Vocabulary>> getState() { return state; }
    public void load() {
        if (cleared || state.getValue() != null && state.getValue().status == ListUiState.Status.LOADING) return;
        if (wordId <= 0) { state.setValue(ListUiState.error(new ApiError("VALIDATION_ERROR", "Mã từ không hợp lệ."))); return; }
        state.setValue(ListUiState.loading());
        request = repository.getVocabulary(topicId, new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> words) {
                if (cleared) return;
                for (Vocabulary word : words) if (word.id == wordId && word.topicId == topicId) {
                    state.setValue(ListUiState.success(Collections.singletonList(word))); return;
                }
                state.setValue(ListUiState.error(new ApiError("NOT_FOUND", "Không tìm thấy từ trong chủ đề này.")));
            }
            @Override public void onError(ApiError error) { if (!cleared) state.setValue(ListUiState.error(error)); }
        });
    }
    @Override protected void onCleared() { cleared = true; if (request != null) request.cancel(); }
    public static ViewModelProvider.Factory factory(TopicRepository repository, long topicId, long wordId) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                if (!type.isAssignableFrom(WordDetailViewModel.class)) throw new IllegalArgumentException("ViewModel không hỗ trợ");
                return type.cast(new WordDetailViewModel(repository, topicId, wordId));
            }
        };
    }
}
