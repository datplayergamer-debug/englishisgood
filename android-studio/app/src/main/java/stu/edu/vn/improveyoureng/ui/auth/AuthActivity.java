package stu.edu.vn.improveyoureng.ui.auth;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import androidx.activity.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.*;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;
import stu.edu.vn.improveyoureng.ui.quiz.QuizActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryExerciseActivity;

public final class AuthActivity extends AppCompatActivity {
    private static final String EXTRA_SESSION_EXPIRED = "session_expired";
    private static final String EXTRA_PASSWORD_CHANGED = "password_changed";
    private static final String EXTRA_RESUME_KEY = "resume_key";
    private static String pendingKey;
    private static long pendingOwner;
    private static Intent pendingDraft;
    private AuthViewModel model;
    private AuthViewModel.Screen shown;
    public static Intent fresh(Context context) {
        return new Intent(context,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }
    static Intent expired(Activity activity) {
        Intent login = fresh(activity).putExtra(EXTRA_SESSION_EXPIRED, true);
        pendingKey = null;
        pendingDraft = null;
        if (activity instanceof QuizActivity) {
            QuizActivity quiz = (QuizActivity) activity;
            pendingOwner = quiz.draftOwner();
            pendingDraft = quiz.resumeDraftIntent();
        } else if (activity instanceof StoryExerciseActivity) {
            StoryExerciseActivity story = (StoryExerciseActivity) activity;
            pendingOwner = story.draftOwner();
            pendingDraft = story.resumeDraftIntent();
        }
        if (pendingDraft != null) {
            pendingKey = java.util.UUID.randomUUID().toString();
            login.putExtra(EXTRA_RESUME_KEY, pendingKey);
        }
        return login;
    }

    private void openLearning() {
        Intent main = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Intent draft = null;
        if (pendingKey != null && pendingKey.equals(getIntent().getStringExtra(EXTRA_RESUME_KEY))) {
            long signedIn = ((TopicApplication) getApplication()).currentUserId();
            if (pendingOwner > 0 && pendingOwner == signedIn) draft = pendingDraft;
            pendingKey = null;
            pendingDraft = null;
        }
        if (draft == null) startActivity(main);
        else startActivities(new Intent[]{main, draft});
        finish();
    }

    public static Intent passwordChanged(Context context) {
        return fresh(context).putExtra(EXTRA_PASSWORD_CHANGED, true);
    }
    public AuthViewModel model() { return model; }
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);EdgeToEdge.enable(this);setContentView(R.layout.activity_auth);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main),(view,insets) -> {
            Insets system=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            int bottom=Math.max(system.bottom,insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            view.setPadding(system.left,system.top,system.right,bottom);return WindowInsetsCompat.CONSUMED;
        });
        var bars=new WindowInsetsControllerCompat(getWindow(),findViewById(R.id.main));
        bars.setAppearanceLightStatusBars(true);bars.setAppearanceLightNavigationBars(true);
        model=new ViewModelProvider(this,AuthViewModel.factory(((TopicApplication)getApplication()).getAuthRepository())).get(AuthViewModel.class);
        if (saved == null && getIntent().getBooleanExtra(EXTRA_PASSWORD_CHANGED, false)) {
            model.show(AuthViewModel.Screen.LOGIN);
            model.notice(getString(R.string.profile_password_changed));
        } else if (saved == null && getIntent().getBooleanExtra(EXTRA_SESSION_EXPIRED, false)) {
            model.show(AuthViewModel.Screen.LOGIN);
            model.notice(getString(R.string.auth_session_expired));
        }
        OnBackPressedCallback back=new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if(model.getState().getValue().busy)return;
                model.show(model.getState().getValue().screen==AuthViewModel.Screen.REGISTER?AuthViewModel.Screen.LOGIN:AuthViewModel.Screen.WELCOME);
            }
        };
        getOnBackPressedDispatcher().addCallback(this,back);
        model.getState().observe(this,state -> {
            if(state.authorized) {
                openLearning();
                return;
            }
            back.setEnabled(state.busy||state.screen!=AuthViewModel.Screen.WELCOME);
            if(shown!=state.screen) {
                shown=state.screen;
                getSupportFragmentManager().beginTransaction().replace(R.id.main,
                        shown==AuthViewModel.Screen.LOGIN?new LoginFragment():shown==AuthViewModel.Screen.REGISTER?new RegisterFragment():new WelcomeFragment()).commitNow();
            }
        });
        model.start();
    }
}
