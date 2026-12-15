package stu.edu.vn.improveyoureng.ui.badges;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.card.MaterialCardView;
import java.util.List;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.LearningBadge;
import stu.edu.vn.improveyoureng.ui.common.LoadState;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlanActivity;

public final class BadgesActivity extends AppCompatActivity {
    private static final String OWNER = "badgeOwner";
    private Model model;

    public static Intent intent(Context context, long owner) {
        return new Intent(context, BadgesActivity.class).putExtra(OWNER, owner);
    }

    @Override protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        var app = (TopicApplication) getApplication();
        long owner = getIntent().getLongExtra(OWNER, 0);
        if (owner <= 0 || app.currentUserId() != owner) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_badges);
        ScrollView root = findViewById(R.id.badges_scroll);
        root.setSmoothScrollingEnabled(false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(findViewById(R.id.badges_title), true);
        findViewById(R.id.badges_back).setOnClickListener(v -> finish());
        findViewById(R.id.badges_continue).setOnClickListener(v -> {
            if (app.currentUserId() == owner) startActivity(DailyPlanActivity.intent(this, owner));
        });

        model = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @Override public <T extends ViewModel> T create(Class<T> type) {
                return type.cast(new Model(app, owner));
            }
        }).get(Model.class);
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        model.state.observe(this, state -> {
            LoadState.render(root, state.data == null && state.error == null,
                    state.error == null ? null : state.error.message);
            findViewById(R.id.badges_content).setVisibility(state.data == null ? View.GONE : View.VISIBLE);
            if (state.data != null) showBadges(state.data);
        });
    }

    @Override protected void onRestart() {
        super.onRestart();
        if (model != null) model.load();
    }

    private void showBadges(List<LearningBadge> badges) {
        var config = getResources().getConfiguration();
        int columns = config.screenWidthDp < 360 || config.fontScale >= 1.3f ? 1 : 2;
        int gap = Math.round(5 * getResources().getDisplayMetrics().density);
        var grid = (GridLayout) findViewById(R.id.badges_grid);
        grid.removeAllViews();
        grid.setColumnCount(columns);
        grid.setRowCount((badges.size() + columns - 1) / columns);
        int awarded = 0;
        for (int i = 0; i < badges.size(); i++) {
            LearningBadge badge = badges.get(i);
            if (badge.earnedAt != null) awarded++;
            var tile = Tile.valueOf(badge.code.name());
            var card = (MaterialCardView) getLayoutInflater().inflate(R.layout.item_learning_badge, grid, false);
            card.setTag(badge.code.name());
            int color = ContextCompat.getColor(this, badge.earnedAt != null ? R.color.green : R.color.text_secondary);
            card.setStrokeColor(color);
            ImageView icon = card.findViewById(R.id.badge_icon);
            icon.setImageResource(tile.icon);
            icon.setColorFilter(color);
            TextView title = card.findViewById(R.id.badge_name);
            title.setText(tile.name);
            ViewCompat.setAccessibilityHeading(title, true);
            var status = (TextView) card.findViewById(R.id.badge_status);
            status.setText(badge.earnedAt == null ? R.string.badges_locked : R.string.badges_awarded);
            status.setTextColor(color);
            ((TextView) card.findViewById(R.id.badge_rule)).setText(tile.rule);

            var params = new GridLayout.LayoutParams(GridLayout.spec(i / columns, GridLayout.FILL),
                    GridLayout.spec(i % columns, GridLayout.FILL, 1f));
            params.width = 0;
            params.height = GridLayout.LayoutParams.WRAP_CONTENT;
            params.setMargins(gap, gap, gap, gap);
            grid.addView(card, params);
        }
        ((TextView) findViewById(R.id.badges_summary)).setText(getString(R.string.badges_summary, awarded + "/" + badges.size()));
    }

    private enum Tile {
        STREAK_7(R.string.badges_streak_name, R.string.badges_streak_rule, R.drawable.ic_badge_streak),
        STREAK_30(R.string.badges_month_name, R.string.badges_month_rule, R.drawable.ic_badge_month),
        DAYS_100(R.string.badges_century_name, R.string.badges_century_rule, R.drawable.ic_badge_century),
        HARD_PLAN(R.string.badges_hard_name, R.string.badges_hard_rule, R.drawable.ic_badge_hard);

        final int name, rule, icon;
        Tile(int name, int rule, int icon) {
            this.name = name;
            this.rule = rule;
            this.icon = icon;
        }
    }

    private static final class Model extends RemoteReadViewModel<List<LearningBadge>> {
        Model(TopicApplication app, long owner) {
            super(() -> app.currentUserId() == owner, callback -> app.getBadgeRepository().refresh(owner, callback));
        }
    }
}
