package stu.edu.vn.improveyoureng.ui.auth;

import android.text.*;
import android.view.View;
import android.widget.*;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import stu.edu.vn.improveyoureng.R;

final class AuthForm {
    static void bind(Fragment fragment,View view,boolean register) {
        AuthViewModel model=((AuthActivity)fragment.requireActivity()).model();
        EditText email=view.findViewById(R.id.auth_email), password=view.findViewById(R.id.auth_password);
        EditText name=register?view.findViewById(R.id.auth_name):null;
        EditText confirmation=register?view.findViewById(R.id.auth_confirmation):null;
        email.setText(model.email);watch(email,value -> model.email=value);
        if(register) { name.setText(model.name);watch(name,value -> model.name=value); }
        View submit=view.findViewById(R.id.auth_submit), change=view.findViewById(R.id.auth_switch);
        view.findViewById(R.id.back_button).setOnClickListener(v -> fragment.requireActivity().getOnBackPressedDispatcher().onBackPressed());
        change.setOnClickListener(v -> model.show(register?AuthViewModel.Screen.LOGIN:AuthViewModel.Screen.REGISTER));
        submit.setOnClickListener(v -> model.submit(register,register?name.getText().toString():"",email.getText().toString(),
                password.getText().toString(),register?confirmation.getText().toString():""));
        (register?confirmation:password).setOnEditorActionListener((v,action,event) -> {
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { submit.performClick();return true; }return false;
        });
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.auth_heading),true);
        model.getState().observe(fragment.getViewLifecycleOwner(),state -> {
            submit.setEnabled(!state.busy);change.setEnabled(!state.busy);
            email.setEnabled(!state.busy);password.setEnabled(!state.busy);
            if(register) { name.setEnabled(!state.busy);confirmation.setEnabled(!state.busy); }
            view.findViewById(R.id.auth_progress).setVisibility(state.busy?View.VISIBLE:View.GONE);
            TextView message=view.findViewById(R.id.auth_message);message.setText(state.message);
            message.setTextColor(fragment.requireContext().getColor(state.error?R.color.orange:R.color.green));
        });
    }
    private interface Changed { void accept(String value); }
    private static void watch(EditText view,Changed changed) {
        view.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence text,int start,int count,int after) {}
            public void onTextChanged(CharSequence text,int start,int before,int count) { changed.accept(text.toString()); }
            public void afterTextChanged(Editable text) {}
        });
    }
}
