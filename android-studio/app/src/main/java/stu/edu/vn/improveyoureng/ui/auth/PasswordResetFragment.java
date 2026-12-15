package stu.edu.vn.improveyoureng.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import stu.edu.vn.improveyoureng.R;

public final class PasswordResetFragment extends Fragment {
    private static final String SCREEN = "screen";

    static PasswordResetFragment forScreen(PasswordResetViewModel.Screen screen) {
        var fragment = new PasswordResetFragment();
        var args = new Bundle();
        args.putString(SCREEN, screen.name());
        fragment.setArguments(args);
        return fragment;
    }

    private PasswordResetViewModel.Screen screen() {
        return PasswordResetViewModel.Screen.valueOf(requireArguments().getString(SCREEN));
    }

    @Override public View onCreateView(LayoutInflater inflater, ViewGroup parent, Bundle saved) {
        int layout;
        switch (screen()) {
            case EMAIL: layout = R.layout.fragment_reset_email; break;
            case CODE: layout = R.layout.fragment_reset_code; break;
            case PASSWORD: layout = R.layout.fragment_reset_password; break;
            default: throw new IllegalStateException("Màn đặt lại không hợp lệ.");
        }
        return inflater.inflate(layout, parent, false);
    }

    @Override public void onViewCreated(View view, Bundle saved) {
        var activity = (PasswordResetActivity) requireActivity();
        var model = activity.model();
        EditText field = view.findViewById(R.id.reset_value);
        EditText confirmation = view.findViewById(R.id.reset_confirmation);
        View submit = view.findViewById(R.id.reset_submit);
        View resend = view.findViewById(R.id.reset_resend);
        switch (screen()) {
            case EMAIL:
                field.setText(model.email());
                submit.setOnClickListener(v -> model.send(field.getText().toString()));
                break;
            case CODE:
                submit.setOnClickListener(v -> model.verify(field.getText().toString()));
                resend.setOnClickListener(v -> model.send(model.email()));
                break;
            case PASSWORD:
                submit.setOnClickListener(v -> model.complete(field.getText().toString(), confirmation.getText().toString()));
                break;
        }
        (confirmation == null ? field : confirmation).setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            submit.performClick();
            return true;
        });
        view.findViewById(R.id.back_button).setOnClickListener(v -> activity.getOnBackPressedDispatcher().onBackPressed());
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.auth_heading), true);
        model.state.observe(getViewLifecycleOwner(), state -> {
            if (state.screen != screen()) return;
            field.setEnabled(!state.busy);
            if (confirmation != null) confirmation.setEnabled(!state.busy);
            if (resend != null) resend.setEnabled(!state.busy);
            submit.setEnabled(!state.busy);
            view.findViewById(R.id.auth_progress).setVisibility(state.busy ? View.VISIBLE : View.GONE);
            TextView message = view.findViewById(R.id.auth_message);
            message.setText(state.message);
            message.setTextColor(requireContext().getColor(state.error ? R.color.orange : R.color.green));
        });
    }
}
