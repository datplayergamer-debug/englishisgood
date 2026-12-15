package stu.edu.vn.improveyoureng.ui.common;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public class RemoteReadViewModel<T> extends ViewModel {
    public static final class State<T> {
        public final T data;
        public final ApiError error;

        State(T data, ApiError error) {
            this.data = data;
            this.error = error;
        }
    }

    public final MutableLiveData<State<T>> state = new MutableLiveData<>();
    private final BooleanSupplier ownsScreen;
    private final Function<AuthRepository.Callback<T>, Request> fetch;
    private Request request;

    public RemoteReadViewModel(BooleanSupplier ownsScreen, Function<AuthRepository.Callback<T>, Request> fetch) {
        this.ownsScreen = ownsScreen;
        this.fetch = fetch;
        load();
    }

    public void load() {
        if (request != null) request.cancel();
        if (!ownsScreen.getAsBoolean()) return;
        state.setValue(new State<>(null, null));
        request = fetch.apply(new AuthRepository.Callback<T>() {
            @Override public void onSuccess(T data) {
                if (ownsScreen.getAsBoolean()) state.setValue(new State<>(data, null));
            }
            @Override public void onError(ApiError error) {
                if (ownsScreen.getAsBoolean()) state.setValue(new State<>(null, error));
            }
        });
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }
}
