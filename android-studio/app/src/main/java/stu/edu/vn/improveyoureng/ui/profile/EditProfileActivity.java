package stu.edu.vn.improveyoureng.ui.profile;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import java.io.File;
import java.io.IOException;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.UserProfile;

public final class EditProfileActivity extends AppCompatActivity {
    static final String NAME = "display_name";
    static final String OWNER = "profile_owner";
    static final String AVATAR_URL = "avatar_url";
    static final String PHOTO = "avatar_photo";
    private static final String EMAIL = "email";
    private EditProfileViewModel model;

    private final androidx.activity.result.ActivityResultLauncher<PickVisualMediaRequest> gallery =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) model.selectPhoto(getContentResolver(), uri, null);
            });
    private final androidx.activity.result.ActivityResultLauncher<Uri> camera =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                File file = cameraFile();
                if (success) model.selectPhoto(getContentResolver(), Uri.fromFile(file), file);
                else file.delete();
            });

    static Intent intent(Context context, UserProfile profile, byte[] existingPhoto) {
        return new Intent(context, EditProfileActivity.class).putExtra(OWNER, profile.id)
                .putExtra(NAME, profile.displayName).putExtra(EMAIL, profile.email)
                .putExtra(AVATAR_URL, profile.avatarUrl).putExtra(PHOTO, existingPhoto);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_edit_profile);
        model = new ViewModelProvider(this).get(EditProfileViewModel.class);
        TopicApplication app = (TopicApplication) getApplication();
        long owner = getIntent().getLongExtra(OWNER, -1);
        EditText name = findViewById(R.id.profile_edit_name);
        TextView email = findViewById(R.id.profile_edit_email);
        ImageView avatar = findViewById(R.id.profile_edit_avatar);
        View select = findViewById(R.id.profile_pick_photo);
        View capture = findViewById(R.id.profile_take_photo);
        name.setText(getIntent().getStringExtra(NAME));
        email.setText(getIntent().getStringExtra(EMAIL));
        ProfileForm.bind(this, model.busy, model.error, model.validationError, name);
        model.start(app.getAuthRepository(), owner, getIntent().getByteArrayExtra(PHOTO),
                getIntent().getStringExtra(AVATAR_URL) != null);
        model.preview.observe(this, photo -> AvatarPhoto.show(avatar, photo));
        model.busy.observe(this, busy -> {
            select.setEnabled(!busy);
            capture.setEnabled(!busy);
        });
        select.setOnClickListener(view -> {
            try {
                gallery.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
            } catch (ActivityNotFoundException ex) {
                model.error.setValue(getString(R.string.profile_gallery_unavailable));
            }
        });
        capture.setOnClickListener(view -> takePhoto());
        findViewById(R.id.profile_submit).setOnClickListener(view ->
                model.save(app.getAuthRepository(), owner, name.getText().toString()));
        model.saved().observe(this, profile -> {
            setResult(RESULT_OK, new Intent().putExtra(OWNER, profile.id).putExtra(NAME, profile.displayName)
                    .putExtra(AVATAR_URL, profile.avatarUrl).putExtra(PHOTO, model.selectedPhoto()));
            finish();
        });
    }

    private File cameraFile() {
        return new File(getCacheDir(), "profile-camera/capture.jpg");
    }

    private void takePhoto() {
        File file = cameraFile();
        try {
            File directory = file.getParentFile();
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Camera cache");
            if (file.exists() && !file.delete()) throw new IOException("Camera cache");
            Uri output = FileProvider.getUriForFile(this, getPackageName() + ".profile-photos", file);
            camera.launch(output);
        } catch (ActivityNotFoundException | IOException ex) {
            model.error.setValue(getString(R.string.profile_camera_unavailable));
        }
    }
}
