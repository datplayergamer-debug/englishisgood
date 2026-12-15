package stu.edu.vn.improveyoureng.ui.story;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.ScrollView;
import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.function.Function;
import java.util.function.Supplier;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.common.LoadState;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

final class StoryUi {
    static final String OWNER = "owner";
    static final String TOPIC = "topic";
    static final String STORY = "story";
    static final String MODE = "mode";
    static final String RESULT = "result";

    static Intent intent(Context context, Class<?> activity, long owner, long topic, long story) {
        return new Intent(context, activity).putExtra(OWNER, owner).putExtra(TOPIC, topic).putExtra(STORY, story);
    }

    static TopicApplication app(AppCompatActivity activity) {
        return (TopicApplication) activity.getApplication();
    }

    static long id(AppCompatActivity activity, String key) {
        return activity.getIntent().getLongExtra(key, -1);
    }

    static boolean owns(AppCompatActivity activity) {
        long owner = id(activity, OWNER);
        return owner > 0 && owner == app(activity).currentUserId();
    }

    static boolean prepare(AppCompatActivity activity, int layout) {
        if (!owns(activity)) {
            activity.finish();
            return false;
        }
        EdgeToEdge.enable(activity);
        activity.setContentView(layout);
        View root = activity.findViewById(R.id.main);
        if (root instanceof ScrollView) ((ScrollView) root).setSmoothScrollingEnabled(false);
        int horizontal = root.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(horizontal + safe.left, safe.top, horizontal + safe.right, safe.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(activity.findViewById(R.id.story_heading), true);
        activity.findViewById(R.id.back_button).setOnClickListener(view ->
                activity.getOnBackPressedDispatcher().onBackPressed());
        return true;
    }

    static <T extends ViewModel> T model(AppCompatActivity activity, Class<T> type, Supplier<T> create) {
        return new ViewModelProvider(activity, new ViewModelProvider.Factory() {
            @NonNull @Override public <M extends ViewModel> M create(@NonNull Class<M> modelClass) {
                return modelClass.cast(create.get());
            }
        }).get(type);
    }

    @SuppressWarnings("unchecked")
    static <T> RemoteReadViewModel<T> read(AppCompatActivity activity, Function<Callback<T>, Request> fetch) {
        TopicApplication app = app(activity);
        long owner = id(activity, OWNER);
        var model = (RemoteReadViewModel<T>) model(activity, RemoteReadViewModel.class,
                () -> new RemoteReadViewModel<>(() -> app.currentUserId() == owner, fetch));
        activity.findViewById(R.id.retry_button).setOnClickListener(view -> model.load());
        return model;
    }

    static boolean render(AppCompatActivity activity, RemoteReadViewModel.State<?> state) {
        if (!owns(activity)) {
            activity.finish();
            return false;
        }
        LoadState.render(activity.findViewById(R.id.main),
                state.data == null && state.error == null, state.error == null ? null : state.error.message);
        activity.findViewById(R.id.story_content).setVisibility(state.data == null ? View.GONE : View.VISIBLE);
        return state.data != null;
    }

    private StoryUi() {}
}
