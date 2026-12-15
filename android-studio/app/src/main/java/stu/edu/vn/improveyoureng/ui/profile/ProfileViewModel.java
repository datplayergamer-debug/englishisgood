package stu.edu.vn.improveyoureng.ui.profile;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class ProfileViewModel extends ViewModel {
    static final class State {
        final UserProfile profile;
        final byte[] avatar;
        final String error;

        State(UserProfile profile, byte[] avatar, String error) {
            this.profile = profile;
            this.avatar = avatar;
            this.error = error;
        }
    }

    private final MutableLiveData<State> state = new MutableLiveData<>(new State(null, null, null));
    private Request request;
    private Request avatarRequest;
    private boolean started;

    LiveData<State> state() { return state; }

    void start(AuthRepository auth) {
        if (!started) load(auth);
    }

    void updated(long owner, String name, String avatarUrl, byte[] newAvatar) {
        State current = state.getValue();
        UserProfile profile = current.profile;
        if (profile == null || profile.id != owner) return;
        if (newAvatar != null && avatarRequest != null) avatarRequest.cancel();
        state.setValue(new State(new UserProfile(owner, profile.email, name, avatarUrl, profile.role),
                newAvatar == null ? current.avatar : newAvatar, null));
    }

    void load(AuthRepository auth) {
        started = true;
        cancelRequests();
        state.setValue(new State(null, null, null));
        request = auth.restore(new AuthRepository.Callback<UserProfile>() {
            @Override public void onSuccess(UserProfile profile) {
                state.setValue(new State(profile, null, null));
                if (profile.avatarUrl != null) {
                    avatarRequest = auth.loadAvatar(profile.id, new AuthRepository.Callback<byte[]>() {
                        @Override public void onSuccess(byte[] photo) {
                            UserProfile current = state.getValue().profile;
                            if (current != null && current.id == profile.id) {
                                state.setValue(new State(current, photo, null));
                            }
                        }

                        @Override public void onError(ApiError failure) {}
                    });
                }
            }

            @Override public void onError(ApiError error) {
                state.setValue(new State(null, null, error.message));
            }
        });
    }

    private void cancelRequests() {
        if (request != null) request.cancel();
        if (avatarRequest != null) avatarRequest.cancel();
    }

    @Override protected void onCleared() {
        cancelRequests();
    }
}
