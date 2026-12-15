package stu.edu.vn.improveyoureng.ui.daily;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

public final class DailyLevelActivity extends AppCompatActivity {

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!DailyUi.prepare(this, R.string.daily_level)) return;
        LinearLayout pane = findViewById(R.id.daily_content);
        getLayoutInflater().inflate(R.layout.daily_level_content, pane, true);
        var app = DailyUi.app(this);
        long owner = DailyUi.owner(this);
        var model = DailyUi.model(this, XpViewModel.class, () -> new XpViewModel(app.getDailyRepository(), owner,
                () -> app.currentUserId() == owner));
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        model.state.observe(this, snapshot -> {
            if (!DailyUi.render(this, snapshot.data, snapshot.error)) return;
            long xp = snapshot.data;
            int progress = (int) (xp % EarnedXpCard.XP_PER_LEVEL);
            ((TextView) findViewById(R.id.level_number)).setText(
                    getString(R.string.daily_level_number, xp / EarnedXpCard.XP_PER_LEVEL + 1));
            ((TextView) findViewById(R.id.level_xp)).setText(getString(R.string.daily_xp, xp));
            ((ProgressBar) findViewById(R.id.level_progress)).setProgress(progress);
            ((TextView) findViewById(R.id.level_next)).setText(
                    getString(R.string.daily_xp_next, progress, EarnedXpCard.XP_PER_LEVEL));
        });
    }

    static final class XpViewModel extends RemoteReadViewModel<Long> {
        XpViewModel(DailyRepository repository, long owner, java.util.function.BooleanSupplier current) {
            super(current, callback -> repository.earnedXp(owner, callback));
        }
    }
}
