package stu.edu.vn.improveyoureng.ui.common;

import android.view.View;
import android.widget.TextView;
import stu.edu.vn.improveyoureng.R;

public final class LoadState {
    private LoadState() {}

    public static void render(View root, boolean loading, String error) {
        root.findViewById(R.id.quiz_loading).setVisibility(loading ? View.VISIBLE : View.GONE);
        ((TextView) root.findViewById(R.id.error_message)).setText(error);
        root.findViewById(R.id.error_state).setVisibility(error == null ? View.GONE : View.VISIBLE);
    }
}
