package stu.edu.vn.improveyoureng.ui.daily;

import android.app.Dialog;
import android.os.Bundle;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.button.MaterialButton;
import stu.edu.vn.improveyoureng.R;

public final class DifficultyDialog extends DialogFragment {
    static final String KEY = "dailyDifficulty";
    private int selected;

    static DifficultyDialog forPlan(DailyPlan plan) {
        var dialog = new DifficultyDialog();
        var args = new Bundle();
        args.putInt(KEY, plan.difficulty.ordinal());
        args.putIntArray("minutes", plan.options.stream().mapToInt(option -> option.minutes).toArray());
        args.putIntArray("points", plan.options.stream().mapToInt(option -> option.basePoints).toArray());
        dialog.setArguments(args);
        return dialog;
    }

    @NonNull @Override public Dialog onCreateDialog(Bundle state) {
        int current = requireArguments().getInt(KEY);
        selected = state == null ? current : state.getInt(KEY, current);
        var dialog = new Dialog(requireContext(), R.style.Theme_Improveyoureng);
        dialog.setContentView(R.layout.dialog_daily_difficulty);
        dialog.findViewById(R.id.back_button).setOnClickListener(view -> dismiss());
        var levels = DailyPlan.Difficulty.values();
        RadioButton[] options = {dialog.findViewById(R.id.difficulty_easy),
                dialog.findViewById(R.id.difficulty_medium), dialog.findViewById(R.id.difficulty_hard)};
        int[] minutes = requireArguments().getIntArray("minutes");
        int[] points = requireArguments().getIntArray("points");
        if (minutes != null && points != null) {
            int[] detailIds = {R.id.difficulty_easy_details, R.id.difficulty_medium_details, R.id.difficulty_hard_details};
            int[] formats = {R.string.daily_choice_easy_details, R.string.daily_choice_medium_details, R.string.daily_choice_hard_details};
            for (int i = 0; i < detailIds.length; i++) {
                ((TextView) dialog.findViewById(detailIds[i])).setText(getString(formats[i], minutes[i], points[i]));
            }
        }
        MaterialButton confirm = dialog.findViewById(R.id.difficulty_confirm);
        Runnable update = () -> {
            for (int i = 0; i < options.length; i++) {
                options[i].setChecked(i == selected);
            }
            confirm.setText(getString(R.string.daily_choice_confirm, getString(DailyUi.difficulty(levels[selected]))));
            confirm.setEnabled(selected > current);
        };
        for (int i = 0; i < options.length; i++) {
            int index = i;
            options[i].setSaveEnabled(false);
            options[i].setEnabled(i >= current);
            options[i].setOnClickListener(view -> {
                selected = index;
                update.run();
            });
        }
        update.run();
        confirm.setOnClickListener(view -> {
            var result = new Bundle();
            result.putInt(KEY, selected);
            getParentFragmentManager().setFragmentResult(KEY, result);
            dismiss();
        });
        return dialog;
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(KEY, selected);
    }
}
