package stu.edu.vn.improveyoureng.ui.daily;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.function.Supplier;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.ApiError;

final class DailyUi {
    static final String OWNER = "dailyOwner";

    static Intent intent(Context context, Class<?> screen, long owner) {
        return new Intent(context, screen).putExtra(OWNER, owner);
    }

    static TopicApplication app(AppCompatActivity screen) { return (TopicApplication) screen.getApplication(); }

    static long owner(AppCompatActivity screen) { return screen.getIntent().getLongExtra(OWNER, -1); }

    static boolean owns(AppCompatActivity screen) { return owner(screen) > 0 && app(screen).currentUserId() == owner(screen); }

    static boolean prepare(AppCompatActivity screen, int title) {
        if (!owns(screen)) {
            screen.finish();
            return false;
        }
        EdgeToEdge.enable(screen);
        screen.setContentView(R.layout.activity_daily);
        android.widget.ScrollView root = screen.findViewById(R.id.main);
        root.setSmoothScrollingEnabled(false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        screen.findViewById(R.id.daily_demo).setVisibility(
                app(screen).getDailyRepository() instanceof MockDailyRepository ? View.VISIBLE : View.GONE);
        TextView heading = screen.findViewById(R.id.daily_heading);
        heading.setText(title);
        ViewCompat.setAccessibilityHeading(heading, true);
        screen.findViewById(R.id.daily_back).setOnClickListener(v -> screen.getOnBackPressedDispatcher().onBackPressed());
        return true;
    }

    static boolean render(AppCompatActivity screen, Object data, ApiError error) {
        if (!owns(screen)) return false;
        screen.findViewById(R.id.daily_loading).setVisibility(data == null && error == null ? View.VISIBLE : View.GONE);
        screen.findViewById(R.id.daily_error).setVisibility(error == null ? View.GONE : View.VISIBLE);
        screen.findViewById(R.id.daily_content).setVisibility(data == null ? View.GONE : View.VISIBLE);
        if (error != null) ((TextView) screen.findViewById(R.id.error_message)).setText(error.message);
        return data != null;
    }

    static void text(LinearLayout parent, CharSequence value, int style) {
        var text = new TextView(parent.getContext(), null, 0, style);
        text.setText(value);
        int gap = Math.round(8 * parent.getResources().getDisplayMetrics().density);
        text.setPadding(0, gap, 0, gap);
        parent.addView(text, new LinearLayout.LayoutParams(-1, -2));
    }

    static <T extends ViewModel> T model(AppCompatActivity screen, Class<T> type, Supplier<T> create) {
        return new ViewModelProvider(screen, new ViewModelProvider.Factory() {
            @Override public <M extends ViewModel> M create(Class<M> modelClass) {
                return modelClass.cast(create.get());
            }
        }).get(type);
    }

    static int difficulty(DailyPlan.Difficulty difficulty) {
        switch (difficulty) {
            case EASY: return R.string.daily_easy;
            case MEDIUM: return R.string.daily_medium;
            default: return R.string.daily_hard;
        }
    }
}
