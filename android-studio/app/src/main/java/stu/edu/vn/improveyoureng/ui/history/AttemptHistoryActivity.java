package stu.edu.vn.improveyoureng.ui.history;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Collections;
import java.util.function.Supplier;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.common.LoadState;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

public final class AttemptHistoryActivity extends AppCompatActivity {
    static final String OWNER = "attemptOwner";

    public static Intent intent(Context context, long owner) {
        return new Intent(context, AttemptHistoryActivity.class).putExtra(OWNER, owner);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        var app = (TopicApplication) getApplication();
        long owner = getIntent().getLongExtra(OWNER, -1);
        if (!owns(app, owner)) {
            finish();
            return;
        }
        RecyclerView list = prepare(this, R.layout.activity_attempt_history);
        var adapter = new AttemptHistoryAdapter(item -> {
            if (owns(app, owner)) startActivity(AttemptDetailActivity.intent(this, owner, item));
        });
        list.setAdapter(adapter);
        var model = model(this, AttemptHistoryViewModel.class,
                () -> new AttemptHistoryViewModel(() -> owns(app, owner), app.getAttemptHistoryRepository()));
        findViewById(R.id.retry_button).setOnClickListener(view -> model.load());
        model.state.observe(this, state -> {
            if (!owns(app, owner)) return;
            render(this, state);
            adapter.submitList(state.data == null ? Collections.emptyList() : state.data);
            findViewById(R.id.attempt_empty).setVisibility(
                    state.data != null && state.data.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!owns((TopicApplication) getApplication(), getIntent().getLongExtra(OWNER, -1))) finish();
    }

    static boolean owns(TopicApplication app, long owner) {
        return owner > 0 && app.currentUserId() == owner;
    }

    static RecyclerView prepare(AppCompatActivity activity, int layout) {
        EdgeToEdge.enable(activity);
        activity.setContentView(layout);
        View root = activity.findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        activity.findViewById(R.id.back_button).setOnClickListener(view -> activity.finish());
        RecyclerView list = activity.findViewById(R.id.attempt_list);
        list.setLayoutManager(new LinearLayoutManager(activity));
        return list;
    }

    static void render(AppCompatActivity activity, RemoteReadViewModel.State<?> state) {
        LoadState.render(activity.findViewById(R.id.main),
                state.data == null && state.error == null, state.error == null ? null : state.error.message);
    }

    static <T extends ViewModel> T model(AppCompatActivity activity, Class<T> type, Supplier<T> build) {
        return new ViewModelProvider(activity, new ViewModelProvider.Factory() {
            @NonNull @Override public <M extends ViewModel> M create(@NonNull Class<M> requested) {
                return requested.cast(build.get());
            }
        }).get(type);
    }
}
