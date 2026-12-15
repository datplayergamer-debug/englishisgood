package stu.edu.vn.improveyoureng.ui.auth;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import stu.edu.vn.improveyoureng.R;

public final class LoginFragment extends Fragment {
    private final androidx.activity.result.ActivityResultLauncher<android.content.Intent> reset =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
                String email = result.getData().getStringExtra(PasswordResetActivity.EMAIL);
                var model = ((AuthActivity) requireActivity()).model();
                model.email = email == null ? "" : email;
                View view = getView();
                if (view != null) ((EditText) view.findViewById(R.id.auth_email)).setText(model.email);
                model.notice(getString(R.string.reset_success));
            });

    public LoginFragment() { super(R.layout.fragment_login); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle saved) {
        AuthForm.bind(this, view, false);
        var model = ((AuthActivity) requireActivity()).model();
        var button = view.findViewById(R.id.auth_forgot);
        button.setOnClickListener(v -> reset.launch(PasswordResetActivity.intent(requireContext(), model.email)));
        model.getState().observe(getViewLifecycleOwner(), state -> button.setEnabled(!state.busy));
    }
}
