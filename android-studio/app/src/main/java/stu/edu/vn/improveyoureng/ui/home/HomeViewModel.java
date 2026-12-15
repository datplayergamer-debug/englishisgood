package stu.edu.vn.improveyoureng.ui.home;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import java.util.List;

public final class HomeViewModel extends ViewModel {
    private final TopicRepository repository;

    private final MutableLiveData<ListUiState<Topic>> state = new MutableLiveData<>();
    private TopicRepository.Request request;

    public HomeViewModel(TopicRepository repository) {
        this.repository = repository;

        load();
    }

    public LiveData<ListUiState<Topic>> getState() { return state; }

    public void load() {
        if (state.getValue() != null && state.getValue().status == ListUiState.Status.LOADING) return;
        state.setValue(ListUiState.loading());
        request = repository.getTopics(new TopicRepository.Callback<Topic>() {
            @Override public void onSuccess(List<Topic> items) { state.setValue(ListUiState.success(items)); }
            @Override public void onError(ApiError error) { state.setValue(ListUiState.error(error)); }
        });
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }

    public static ViewModelProvider.Factory factory(TopicRepository repository) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                if (!modelClass.isAssignableFrom(HomeViewModel.class)) throw new IllegalArgumentException("ViewModel không hỗ trợ");
                return modelClass.cast(new HomeViewModel(repository));
            }
        };
    }
}
