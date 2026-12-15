package stu.edu.vn.improveyoureng.ui.story;

import android.app.Dialog;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import stu.edu.vn.improveyoureng.R;

public final class StorySubmitDialog extends DialogFragment {
    static final String REQUEST = "submitStory";

    static StorySubmitDialog create(int empty) {
        var dialog = new StorySubmitDialog();
        var args = new Bundle();
        args.putInt("empty", empty);
        dialog.setArguments(args);
        return dialog;
    }

    @NonNull @Override public Dialog onCreateDialog(Bundle state) {
        int empty = requireArguments().getInt("empty");
        return new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.story_check)
                .setMessage(getString(R.string.story_confirm, empty))
                .setNegativeButton(R.string.story_edit, null)
                .setPositiveButton(R.string.story_submit,
                        (dialog, button) -> getParentFragmentManager().setFragmentResult(REQUEST, new Bundle()))
                .create();
    }
}
