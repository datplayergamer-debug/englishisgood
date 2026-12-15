package stu.edu.vn.improveyoureng.ui.ai;

import android.os.Bundle;
import android.view.View;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;

public final class AiFragment extends Fragment {
    private AiViewModel model;
    private OnBackPressedCallback back;

    public AiFragment() { super(R.layout.fragment_ai); }

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        var app = (TopicApplication) requireActivity().getApplication();
        model = new ViewModelProvider(this, AiViewModel.factory(app.getAiRepository(), app.getNotebookRepository())).get(AiViewModel.class);
    }

    AiViewModel model() { return model; }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        back = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                model.back();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), back);
        model.screen.observe(getViewLifecycleOwner(), screen -> {
            var children = getChildFragmentManager();
            var previous = children.findFragmentById(R.id.ai_container);
            if (previous == null || !screen.name().equals(previous.getTag())) {
                Fragment next = AiScreenFragment.forScreen(screen);
                children.beginTransaction().setReorderingAllowed(true)
                        .replace(R.id.ai_container, next, screen.name()).commit();
            }
            updateBack();
        });
    }

    @Override public void onResume() {
        super.onResume();
        updateBack();
    }

    @Override public void onPause() {
        if (back != null) back.setEnabled(false);
        super.onPause();
    }

    private void updateBack() {
        if (back != null) back.setEnabled(isResumed() && model.screen.getValue() != AiViewModel.Screen.LOOKUP);
    }
}
