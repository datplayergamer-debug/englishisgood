package stu.edu.vn.improveyoureng.ui.home;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import java.util.List;

public final class TopicDetailViewModel extends ViewModel {
    private final TopicRepository repository;
    private final long topicId;
    private final MutableLiveData<ListUiState<Vocabulary>> state = new MutableLiveData<>();
    private TopicRepository.Request request;

    public TopicDetailViewModel(TopicRepository repository, long topicId) {
        this.repository = repository;
        this.topicId = topicId;
        load();
    }

    public LiveData<ListUiState<Vocabulary>> getState() { return state; }

    public void load() {
        if (state.getValue() != null && state.getValue().status == ListUiState.Status.LOADING) return;
        state.setValue(ListUiState.loading());
        request = repository.getVocabulary(topicId, new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> items) { state.setValue(ListUiState.success(items)); }
            @Override public void onError(ApiError error) { state.setValue(ListUiState.error(error)); }
        });
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }

    public static ViewModelProvider.Factory factory(TopicRepository repository, long topicId) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                if (!modelClass.isAssignableFrom(TopicDetailViewModel.class)) throw new IllegalArgumentException("ViewModel không hỗ trợ");
                return modelClass.cast(new TopicDetailViewModel(repository, topicId));
            }
        };
    }
}
