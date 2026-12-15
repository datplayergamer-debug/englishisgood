package stu.edu.vn.improveyoureng.ui.auth;

import android.os.SystemClock;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.function.Function;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.remote.RemotePasswordResetRepository;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

final class PasswordResetViewModel extends ViewModel {
    enum Screen { EMAIL, CODE, PASSWORD, DONE }

    static final class State {
        final Screen screen;
        final boolean busy;
        final boolean error;
        final String message;

        State(Screen screen, boolean busy, boolean error, String message) {
            this.screen = screen;
            this.busy = busy;
            this.error = error;
            this.message = message;
        }
    }

    final MutableLiveData<State> state = new MutableLiveData<>(new State(Screen.EMAIL, false, false, ""));
    private final RemotePasswordResetRepository repo;
    private final Function<Integer, String> strings;
    private String email;
    private String proof;
    private String lastSentEmail;
    private long lastSentAt;
    private Request request;

    PasswordResetViewModel(RemotePasswordResetRepository repo, String email, Function<Integer, String> strings) {
        this.repo = repo;
        this.email = email == null ? "" : email;
        this.strings = strings;
    }

    String email() { return email; }

    void send(String value) {
        if (state.getValue().busy) return;
        String address = value.trim().toLowerCase(java.util.Locale.ROOT);
        if (address.length() > 255 || !address.matches("[^\\s@]+@[^\\s@]+")) {
            fail(R.string.reset_invalid_email);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (address.equals(lastSentEmail) && now - lastSentAt < 60_000) {
            fail(R.string.reset_resend_wait);
            return;
        }
        email = address;
        proof = null;
        busy();
        request = repo.sendCode(address, callback(ignored -> {
            lastSentEmail = address;
            lastSentAt = SystemClock.elapsedRealtime();
            show(Screen.CODE, strings.apply(R.string.reset_sent));
        }));
    }

    void verify(String code) {
        if (state.getValue().busy) return;
        if (!code.matches("[0-9]{6}")) {
            fail(R.string.reset_invalid_code);
            return;
        }
        busy();
        request = repo.verify(email, code, callback(token -> {
            proof = token;
            show(Screen.PASSWORD, "");
        }));
    }

    void complete(String password, String confirmation) {
        if (state.getValue().busy || proof == null) return;
        if (password.length() < 12 || password.trim().isEmpty()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            fail(R.string.reset_invalid_password);
            return;
        }
        if (!password.equals(confirmation)) {
            fail(R.string.reset_password_mismatch);
            return;
        }
        busy();
        request = repo.complete(email, proof, password, callback(ignored -> {
            proof = null;
            show(Screen.DONE, "");
        }));
    }

    boolean back() {
        var current = state.getValue();
        if (current.busy) return true;
        if (current.screen == Screen.EMAIL) return false;
        proof = null;
        show(Screen.EMAIL, "");
        return true;
    }

    private <T> Callback<T> callback(Consumer<T> success) {
        return new Callback<T>() {
            @Override public void onSuccess(T value) { success.accept(value); }
            @Override public void onError(ApiError error) {
                state.setValue(new State(state.getValue().screen, false, true, error.message));
            }
        };
    }

    private void busy() {
        state.setValue(new State(state.getValue().screen, true, false, ""));
    }

    private void fail(int message) {
        state.setValue(new State(state.getValue().screen, false, true, strings.apply(message)));
    }

    private void show(Screen screen, String message) {
        state.setValue(new State(screen, false, false, message));
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
        proof = null;
    }
}
