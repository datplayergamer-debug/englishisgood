package stu.edu.vn.improveyoureng.ui.auth;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;

public final class PasswordResetActivity extends AppCompatActivity {
    static final String EMAIL = "resetEmail";
    private PasswordResetViewModel model;
    private PasswordResetViewModel.Screen shown;

    static Intent intent(Context context, String email) {
        return new Intent(context, PasswordResetActivity.class).putExtra(EMAIL, email);
    }

    PasswordResetViewModel model() { return model; }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_auth);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int bottom = Math.max(safe.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            view.setPadding(safe.left, safe.top, safe.right, bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        var app = (TopicApplication) getApplication();
        model = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @Override public <T extends ViewModel> T create(Class<T> type) {
                return type.cast(new PasswordResetViewModel(app.getPasswordResetRepository(),
                        getIntent().getStringExtra(EMAIL), app::getString));
            }
        }).get(PasswordResetViewModel.class);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (!model.back()) finish();
            }
        });
        model.state.observe(this, state -> {
            if (state.screen == PasswordResetViewModel.Screen.DONE) {
                setResult(RESULT_OK, new Intent().putExtra(EMAIL, model.email()));
                finish();
            } else if (shown != state.screen) {
                shown = state.screen;
                WindowCompat.getInsetsController(getWindow(), findViewById(R.id.main)).hide(WindowInsetsCompat.Type.ime());
                getSupportFragmentManager().beginTransaction().replace(R.id.main, PasswordResetFragment.forScreen(shown))
                        .commitNow();
            }
        });
    }
}
