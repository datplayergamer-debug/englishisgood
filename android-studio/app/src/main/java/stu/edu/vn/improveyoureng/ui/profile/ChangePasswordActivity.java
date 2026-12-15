package stu.edu.vn.improveyoureng.ui.profile;

import android.os.Bundle;
import android.widget.EditText;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;

public final class ChangePasswordActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_change_password);
        ChangePasswordViewModel model = new ViewModelProvider(this).get(ChangePasswordViewModel.class);
        EditText current = findViewById(R.id.profile_current_password);
        EditText replacement = findViewById(R.id.profile_new_password);
        EditText confirmation = findViewById(R.id.profile_confirm_password);
        ProfileForm.bind(this, model.busy, model.error, model.validationError, current, replacement, confirmation);
        findViewById(R.id.profile_submit).setOnClickListener(view ->
                model.submit(((TopicApplication) getApplication()).getAuthRepository(), current.getText().toString(),
                        replacement.getText().toString(), confirmation.getText().toString()));
        model.changed.observe(this, changed -> {
            if (changed && !isFinishing()) {
                startActivity(AuthActivity.passwordChanged(this));
                finish();
            }
        });
    }
}
