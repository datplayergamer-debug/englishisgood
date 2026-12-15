package stu.edu.vn.improveyoureng.ui.profile;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class EditProfileViewModel extends ViewModel {
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<String> error = new MutableLiveData<>();
    final MutableLiveData<Integer> validationError = new MutableLiveData<>();
    final MutableLiveData<byte[]> preview = new MutableLiveData<>(null);
    private final MutableLiveData<UserProfile> saved = new MutableLiveData<>();
    private final ExecutorService photos = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Request request;
    private Request currentPhoto;
    private boolean started;
    private byte[] selected;

    LiveData<UserProfile> saved() { return saved; }
    byte[] selectedPhoto() { return selected; }

    void start(AuthRepository auth, long owner, byte[] initial, boolean hasAvatar) {
        if (started) return;
        started = true;
        preview.setValue(initial);
        if (initial != null || !hasAvatar) return;
        currentPhoto = auth.loadAvatar(owner, new AuthRepository.Callback<byte[]>() {
            @Override public void onSuccess(byte[] photo) {
                if (selected == null) preview.setValue(photo);
            }

            @Override public void onError(ApiError failure) {}
        });
    }

    void selectPhoto(ContentResolver resolver, Uri uri, File temporary) {
        error.setValue(null);
        validationError.setValue(null);
        busy.setValue(true);
        photos.execute(() -> {
            try {
                byte[] photo = AvatarPhoto.fromUri(resolver, uri);
                main.post(() -> {
                    selected = photo;
                    preview.setValue(photo);
                    busy.setValue(false);
                });
            } catch (IOException | RuntimeException ex) {
                main.post(() -> {
                    validationError.setValue(R.string.profile_invalid_photo);
                    busy.setValue(false);
                });
            } finally {
                if (temporary != null) temporary.delete();
            }
        });
    }

    void save(AuthRepository auth, long owner, String input) {
        if (Boolean.TRUE.equals(busy.getValue()) || saved.getValue() != null) return;
        String name = input.replaceAll("^\\p{javaWhitespace}+|\\p{javaWhitespace}+$", "");
        error.setValue(null);
        validationError.setValue(null);
        if (name.isEmpty() || name.length() > 100) {
            validationError.setValue(R.string.profile_invalid_name);
            return;
        }
        busy.setValue(true);
        request = auth.updateProfile(owner, name, selected, new AuthRepository.Callback<UserProfile>() {
            @Override public void onSuccess(UserProfile profile) {
                saved.setValue(profile);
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
        if (currentPhoto != null) currentPhoto.cancel();
        photos.shutdown();
    }
}
