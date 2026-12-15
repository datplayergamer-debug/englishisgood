package stu.edu.vn.improveyoureng.ui.leaderboard;

import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlanActivity;

public final class LeaderboardRulesActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_leaderboard_rules);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.leaderboard_rules_scroll), (view, insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        for (int heading : new int[] { R.id.leaderboard_rules_title, R.id.leaderboard_rules_week,
                R.id.leaderboard_rules_rewards, R.id.leaderboard_rules_tie }) {
            ViewCompat.setAccessibilityHeading(findViewById(heading), true);
        }
        findViewById(R.id.leaderboard_rules_back).setOnClickListener(v -> finish());
        findViewById(R.id.leaderboard_open_daily).setOnClickListener(v -> {
            long owner = ((TopicApplication) getApplication()).currentUserId();
            if (owner > 0) startActivity(DailyPlanActivity.intent(this, owner));
        });
    }
}
