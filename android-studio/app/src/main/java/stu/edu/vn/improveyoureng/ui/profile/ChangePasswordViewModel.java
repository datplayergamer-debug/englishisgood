package stu.edu.vn.improveyoureng.ui.profile;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.nio.charset.StandardCharsets;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class ChangePasswordViewModel extends ViewModel {
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<String> error = new MutableLiveData<>();
    final MutableLiveData<Integer> validationError = new MutableLiveData<>();
    final MutableLiveData<Boolean> changed = new MutableLiveData<>(false);
    private Request request;

    void submit(AuthRepository auth, String current, String replacement, String confirmation) {
        if (Boolean.TRUE.equals(busy.getValue()) || Boolean.TRUE.equals(changed.getValue())) return;
        error.setValue(null);
        validationError.setValue(null);
        if (current.trim().isEmpty() || current.getBytes(StandardCharsets.UTF_8).length > 72) {
            validationError.setValue(R.string.profile_invalid_current_password);
            return;
        }
        if (replacement.trim().isEmpty() || replacement.length() < 12
                || replacement.getBytes(StandardCharsets.UTF_8).length > 72) {
            validationError.setValue(R.string.profile_invalid_new_password);
            return;
        }
        if (!replacement.equals(confirmation)) {
            validationError.setValue(R.string.profile_password_mismatch);
            return;
        }
        busy.setValue(true);
        request = auth.changePassword(current, replacement, new AuthRepository.Callback<Void>() {
            @Override public void onSuccess(Void ignored) {
                changed.setValue(true);
                busy.setValue(false);
            }

            @Override public void onError(ApiError failure) {
                error.setValue(failure.message);
                busy.setValue(false);
            }
        });
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }
}
