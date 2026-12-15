package stu.edu.vn.improveyoureng.ui.quiz;

import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.common.LoadState;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.QuizResult;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

final class QuizUi {
    static final String OWNER = "quizOwner";
    static final String TOPIC = "quizTopic";
    static final String QUIZ = "quizVersion";

    private QuizUi() {}

    static Intent intent(Context context, Class<?> activity, long owner, long topicId, long quizId) {
        return new Intent(context, activity).putExtra(OWNER, owner).putExtra(TOPIC, topicId).putExtra(QUIZ, quizId);
    }

    static boolean hasOwner(AppCompatActivity activity) {
        return ((TopicApplication) activity.getApplication()).getQuizDraftStore()
                .isOwner(activity.getIntent().getLongExtra(OWNER, -1));
    }

    static void prepare(AppCompatActivity activity) {
        EdgeToEdge.enable(activity);
        View root = activity.findViewById(R.id.main);
        ViewCompat.setAccessibilityHeading(activity.findViewById(R.id.quiz_heading), true);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(activity.getWindow(), root);
        bars.setAppearanceLightStatusBars(true);
        bars.setAppearanceLightNavigationBars(true);
        int horizontal = root.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(horizontal + safe.left, safe.top, horizontal + safe.right, safe.bottom);
            return insets;
        });
        activity.findViewById(R.id.back_button).setOnClickListener(
                view -> activity.getOnBackPressedDispatcher().onBackPressed());
    }

    static <T extends ViewModel> T model(AppCompatActivity activity, Class<T> type, Supplier<T> build) {
        return new ViewModelProvider(activity, new ViewModelProvider.Factory() {
            @NonNull @Override public <M extends ViewModel> M create(@NonNull Class<M> modelClass) {
                return modelClass.cast(build.get());
            }
        }).get(type);
    }

    static final String ATTEMPT = "quizAttempt";
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter SUBMITTED_AT = DateTimeFormatter
            .ofPattern("HH:mm · dd/MM/yyyy", VIETNAMESE).withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    static String score(QuizResult.Summary summary) {
        return String.format(VIETNAMESE, "%.2f", summary.score);
    }

    static String submittedAt(QuizResult.Summary summary) {
        return SUBMITTED_AT.format(summary.submittedAt);
    }

    static UUID attemptId(AppCompatActivity activity) {
        String raw = activity.getIntent().getStringExtra(ATTEMPT);
        if (raw == null) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    static <T> RemoteReadViewModel<T> readModel(AppCompatActivity activity, Function<AuthRepository.Callback<T>, Request> fetch) {
        TopicApplication app = (TopicApplication) activity.getApplication();
        long owner = activity.getIntent().getLongExtra(OWNER, -1);
        return model(activity, RemoteReadViewModel.class,
                () -> new RemoteReadViewModel<>(() -> app.getQuizDraftStore().isOwner(owner), fetch));
    }

    static boolean renderRead(AppCompatActivity activity, RemoteReadViewModel.State<?> state) {
        if (!hasOwner(activity)) return false;
        LoadState.render(activity.findViewById(R.id.main),
                state.data == null && state.error == null, state.error == null ? null : state.error.message);
        return state.data != null;
    }

    static void renderError(AppCompatActivity activity, ApiError error) {
        activity.findViewById(R.id.error_state).setVisibility(error == null ? View.GONE : View.VISIBLE);
        if (error != null) ((TextView) activity.findViewById(R.id.error_message)).setText(error.message);
    }
}
