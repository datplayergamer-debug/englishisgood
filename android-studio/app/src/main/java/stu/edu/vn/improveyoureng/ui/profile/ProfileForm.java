package stu.edu.vn.improveyoureng.ui.profile;

import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.LiveData;
import stu.edu.vn.improveyoureng.R;

final class ProfileForm {
    private ProfileForm() {}

    static void bind(AppCompatActivity activity, LiveData<Boolean> busy, LiveData<String> error,
                     LiveData<Integer> validation, EditText... fields) {
        EdgeToEdge.enable(activity);
        View root = activity.findViewById(R.id.profile_form);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(activity.getWindow(), root);
        bars.setAppearanceLightStatusBars(true);
        bars.setAppearanceLightNavigationBars(true);

        View back = activity.findViewById(R.id.back_button);
        View submit = activity.findViewById(R.id.profile_submit);
        TextView status = activity.findViewById(R.id.profile_form_status);
        OnBackPressedCallback blockBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {}
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, blockBack);
        back.setOnClickListener(view -> activity.finish());
        fields[fields.length - 1].setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            if (submit.isEnabled()) submit.performClick();
            return true;
        });
        busy.observe(activity, pending -> {
            back.setEnabled(!pending);
            submit.setEnabled(!pending);
            blockBack.setEnabled(pending);
            for (View field : fields) field.setEnabled(!pending);
            renderStatus(activity, status, pending, error.getValue(), validation.getValue());
        });
        error.observe(activity, message ->
                renderStatus(activity, status, busy.getValue(), message, validation.getValue()));
        validation.observe(activity, message ->
                renderStatus(activity, status, busy.getValue(), error.getValue(), message));
    }

    private static void renderStatus(AppCompatActivity activity, TextView status, boolean busy,
                                     String error, Integer validation) {
        String message = busy ? activity.getString(R.string.profile_saving)
                : validation != null ? activity.getString(validation) : error;
        status.setText(message);
        status.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }
}
