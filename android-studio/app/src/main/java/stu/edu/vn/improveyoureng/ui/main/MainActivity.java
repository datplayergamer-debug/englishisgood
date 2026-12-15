package stu.edu.vn.improveyoureng.ui.main;

import android.os.Bundle;
import android.view.View;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlan;
import stu.edu.vn.improveyoureng.ui.home.HomeFragment;
import stu.edu.vn.improveyoureng.ui.ai.AiFragment;
import stu.edu.vn.improveyoureng.ui.leaderboard.LeaderboardFragment;
import stu.edu.vn.improveyoureng.ui.notebook.NotebookFragment;
import stu.edu.vn.improveyoureng.ui.profile.ProfileFragment;

public class MainActivity extends AppCompatActivity {
    private BottomNavigationView navigation;
    private OnBackPressedCallback tabBack;
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this); setContentView(R.layout.activity_main);
        navigation = findViewById(R.id.main_navigation);
        tabBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { showLearning(); }
        };
        getOnBackPressedDispatcher().addCallback(this, tabBack);
        navigation.setOnItemSelectedListener(item -> { showTab(item.getItemId()); return true; });
        navigation.setOnItemReselectedListener(item -> {});
        int selected = savedInstanceState == null ? R.id.nav_learn : savedInstanceState.getInt("selectedTab", R.id.nav_learn);
        navigation.setSelectedItemId(selected);
        if (getSupportFragmentManager().findFragmentByTag("learn") == null
                && getSupportFragmentManager().findFragmentByTag("notebook") == null
                && getSupportFragmentManager().findFragmentByTag("profile") == null
                && getSupportFragmentManager().findFragmentByTag("ai") == null
                && getSupportFragmentManager().findFragmentByTag("leaderboard") == null) showTab(selected);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(getWindow(), findViewById(R.id.main));
        bars.setAppearanceLightStatusBars(true); bars.setAppearanceLightNavigationBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets system = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            navigation.setVisibility(keyboard > system.bottom ? View.GONE : View.VISIBLE);
            view.setPadding(system.left, system.top, system.right, Math.max(system.bottom, keyboard));
            return WindowInsetsCompat.CONSUMED;
        });
    }
    @Override protected void onStart() {
        super.onStart();
        var app = (TopicApplication) getApplication();
        long owner = app.currentUserId();
        if (owner > 0) {
            app.getDailyRepository().today(owner, new Callback<DailyPlan>() {
                @Override public void onSuccess(DailyPlan plan) {}
                @Override public void onError(ApiError error) {}
            });
        }
    }

    public void showLearning() { navigation.setSelectedItemId(R.id.nav_learn); }
    private void showTab(int selected) {
        String tag = selected == R.id.nav_profile ? "profile"
                : selected == R.id.nav_notebook ? "notebook" : selected == R.id.nav_ai ? "ai"
                : selected == R.id.nav_leaderboard ? "leaderboard" : "learn";
        Fragment target = getSupportFragmentManager().findFragmentByTag(tag);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            transaction.hide(fragment).setMaxLifecycle(fragment, Lifecycle.State.STARTED);
        }
        if (target == null) {
            target = selected == R.id.nav_profile ? new ProfileFragment()
                    : selected == R.id.nav_notebook ? new NotebookFragment()
                    : selected == R.id.nav_ai ? new AiFragment()
                    : selected == R.id.nav_leaderboard ? new LeaderboardFragment() : new HomeFragment();
            transaction.add(R.id.home_container, target, tag);
        }
        transaction.show(target).setMaxLifecycle(target, Lifecycle.State.RESUMED).commitNow();
        tabBack.setEnabled(selected != R.id.nav_learn);
    }
    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("selectedTab", navigation.getSelectedItemId());
        super.onSaveInstanceState(outState);
    }
}
