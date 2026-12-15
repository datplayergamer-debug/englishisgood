package stu.edu.vn.improveyoureng.ui.auth;
import android.os.Bundle;
import android.view.*;
import android.widget.TextView;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import stu.edu.vn.improveyoureng.R;
public final class WelcomeFragment extends Fragment {
    public WelcomeFragment() { super(R.layout.fragment_welcome); }
    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle saved) {
        androidx.core.view.ViewCompat.setAccessibilityHeading(view.findViewById(R.id.auth_heading),true);
        AuthViewModel model=((AuthActivity)requireActivity()).model();
        view.findViewById(R.id.auth_login).setOnClickListener(v -> model.show(AuthViewModel.Screen.LOGIN));
        view.findViewById(R.id.auth_register).setOnClickListener(v -> model.show(AuthViewModel.Screen.REGISTER));
        view.findViewById(R.id.auth_retry).setOnClickListener(v -> model.restore());
        model.getState().observe(getViewLifecycleOwner(),state -> {
            view.findViewById(R.id.auth_login).setEnabled(!state.busy);
            view.findViewById(R.id.auth_register).setEnabled(!state.busy);
            view.findViewById(R.id.auth_retry).setVisibility(state.retry?View.VISIBLE:View.GONE);
            view.findViewById(R.id.auth_progress).setVisibility(state.busy?View.VISIBLE:View.GONE);
            ((TextView)view.findViewById(R.id.auth_message)).setText(state.message);
        });
    }
}
