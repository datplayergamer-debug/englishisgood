package stu.edu.vn.improveyoureng.ui.story;

import android.app.Dialog;
import android.os.Bundle;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryModeDialogFragment extends DialogFragment {
    static final String REQUEST = "storyMode";
    private static final String TITLE = "storyTitle";

    static StoryModeDialogFragment forStory(CharSequence title) {
        var fragment = new StoryModeDialogFragment();
        var args = new Bundle();
        args.putCharSequence(TITLE, title);
        fragment.setArguments(args);
        return fragment;
    }

    @NonNull @Override public Dialog onCreateDialog(Bundle state) {
        var dialog = new Dialog(requireContext(), R.style.Theme_Improveyoureng);
        dialog.setContentView(R.layout.dialog_story_mode);
        ((TextView) dialog.findViewById(R.id.choice_subtitle)).setText(requireArguments().getCharSequence(TITLE));
        dialog.findViewById(R.id.back_button).setOnClickListener(view -> dismiss());
        dialog.findViewById(R.id.mode_easy).setOnClickListener(view -> select(Story.Mode.EASY));
        dialog.findViewById(R.id.mode_hard).setOnClickListener(view -> select(Story.Mode.HARD));
        return dialog;
    }

    private void select(Story.Mode mode) {
        var result = new Bundle();
        result.putString(StoryUi.MODE, mode.name());
        getParentFragmentManager().setFragmentResult(REQUEST, result);
        dismiss();
    }
}
