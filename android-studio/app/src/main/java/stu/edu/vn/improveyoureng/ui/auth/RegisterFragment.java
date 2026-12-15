package stu.edu.vn.improveyoureng.ui.auth;
import android.os.Bundle;
import android.view.View;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import stu.edu.vn.improveyoureng.R;
public final class RegisterFragment extends Fragment {
    public RegisterFragment() { super(R.layout.fragment_register); }
    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle saved) { AuthForm.bind(this,view,true); }
}
