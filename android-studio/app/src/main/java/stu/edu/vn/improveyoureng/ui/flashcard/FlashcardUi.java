package stu.edu.vn.improveyoureng.ui.flashcard;

import android.view.View;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

final class FlashcardUi {
    private FlashcardUi() {}

    static void prepare(AppCompatActivity activity) {
        EdgeToEdge.enable(activity);
        View root = activity.findViewById(R.id.main);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(activity.getWindow(), root);
        bars.setAppearanceLightStatusBars(true);
        bars.setAppearanceLightNavigationBars(true);
        int padding = root.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets system = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding + system.left, system.top, padding + system.right, system.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(activity.findViewById(R.id.flashcard_heading), true);
        activity.findViewById(R.id.back_button).setOnClickListener(v -> activity.getOnBackPressedDispatcher().onBackPressed());
    }

    static void renderData(AppCompatActivity activity, ListUiState<?> state) {
        activity.findViewById(R.id.flashcard_content).setVisibility(state.status == ListUiState.Status.CONTENT ? View.VISIBLE : View.GONE);
        activity.findViewById(R.id.loading_state).setVisibility(state.status == ListUiState.Status.LOADING ? View.VISIBLE : View.GONE);
        activity.findViewById(R.id.empty_state).setVisibility(state.status == ListUiState.Status.EMPTY ? View.VISIBLE : View.GONE);
        activity.findViewById(R.id.error_state).setVisibility(state.status == ListUiState.Status.ERROR ? View.VISIBLE : View.GONE);
        if (state.error != null) ((TextView) activity.findViewById(R.id.error_message)).setText(state.error.message);
    }
}
