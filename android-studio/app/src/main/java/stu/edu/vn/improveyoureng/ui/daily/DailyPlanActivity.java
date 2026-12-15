package stu.edu.vn.improveyoureng.ui.daily;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import com.google.android.material.button.MaterialButton;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.flashcard.FlashcardIntroActivity;
import stu.edu.vn.improveyoureng.ui.quiz.QuizIntroActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryReadActivity;

public final class DailyPlanActivity extends AppCompatActivity {
    private DailyPlanViewModel model;

    public static Intent intent(Context context, long owner) {
        return DailyUi.intent(context, DailyPlanActivity.class, owner);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!DailyUi.prepare(this, R.string.daily_title)) return;
        LinearLayout content = findViewById(R.id.daily_content);
        getLayoutInflater().inflate(R.layout.daily_plan_content, content, true);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.daily_task_heading), true);
        long owner = DailyUi.owner(this);
        var app = DailyUi.app(this);
        model = DailyUi.model(this, DailyPlanViewModel.class, () -> new DailyPlanViewModel(
                app.getDailyRepository(), owner, () -> app.currentUserId() == owner));
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        findViewById(R.id.daily_level_open).setOnClickListener(v ->
                startActivity(DailyUi.intent(this, DailyLevelActivity.class, owner)));
        findViewById(R.id.daily_history_open).setOnClickListener(v ->
                startActivity(DailyUi.intent(this, PointHistoryActivity.class, owner)));

        findViewById(R.id.daily_continue).setOnClickListener(v -> finish());

        var dialogs = getSupportFragmentManager();
        dialogs.setFragmentResultListener(DifficultyDialog.KEY, this, (key, result) ->
                model.upgrade(DailyPlan.Difficulty.values()[result.getInt(key)]));
        findViewById(R.id.daily_upgrade).setOnClickListener(v -> {
            var current = model.plan.getValue();
            if (current != null && current.difficulty != DailyPlan.Difficulty.HARD
                    && dialogs.findFragmentByTag(DifficultyDialog.KEY) == null) {
                DifficultyDialog.forPlan(current).showNow(dialogs, DifficultyDialog.KEY);
            }
        });
        model.plan.observe(this, ignored -> render());
        model.error.observe(this, ignored -> render());
        model.busy.observe(this, busy -> findViewById(R.id.daily_upgrade).setEnabled(!busy));
    }

    @Override protected void onResume() {
        super.onResume();
        if (model == null) return;
        if (DailyUi.owns(this)) model.load();
        else finish();
    }

    private void render() {
        var plan = model.plan.getValue();
        if (!DailyUi.render(this, plan, model.error.getValue())) return;
        boolean completed = plan.status == DailyPlan.Status.COMPLETED;
        ((TextView) findViewById(R.id.daily_heading)).setText(completed
                ? R.string.daily_completed : R.string.daily_title);
        findViewById(R.id.daily_completed_panel).setVisibility(completed ? View.VISIBLE : View.GONE);
        TextView status = findViewById(R.id.daily_status);
        status.setText(R.string.daily_pending);
        status.setVisibility(completed ? View.GONE : View.VISIBLE);
        if (completed) {
            ((TextView) findViewById(R.id.daily_completed_streak)).setText(
                    getString(R.string.daily_completed_streak, plan.streakCount));
            ((TextView) findViewById(R.id.daily_completed_difficulty)).setText(
                    getString(R.string.daily_completed_difficulty, getString(DailyUi.difficulty(plan.difficulty))));
            ((TextView) findViewById(R.id.daily_completed_points)).setText(
                    getString(R.string.daily_completed_points, plan.earnedPoints));
        }
        ((TextView) findViewById(R.id.daily_summary)).setText(getString(R.string.daily_summary,
                getString(DailyUi.difficulty(plan.difficulty)), plan.earnedPoints, plan.streakCount));
        ((TextView) findViewById(R.id.daily_time)).setText(getString(R.string.daily_time,
                plan.activeSeconds / 60, plan.activeSeconds % 60, plan.requiredSeconds / 60));
        ProgressBar progress = findViewById(R.id.daily_progress);
        progress.setMax(plan.requiredSeconds);
        progress.setProgress(plan.activeSeconds);
        findViewById(R.id.daily_upgrade).setVisibility(plan.difficulty == DailyPlan.Difficulty.HARD ? View.GONE : View.VISIBLE);
        LinearLayout list = findViewById(R.id.daily_task_list);
        list.removeAllViews();
        for (var task : plan.tasks) {
            String label = taskLabel(task);
            if (task.completedAt != null) {
                DailyUi.text(list, getString(R.string.daily_task_done, label), R.style.Text_Body);
                continue;
            }
            var row = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            row.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
            row.setText(label);
            row.setOnClickListener(v -> open(task));
            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private String taskLabel(DailyPlan.Task task) {
        if (task.targetTitle != null && task.type != DailyPlan.Type.STORY) return task.targetTitle;
        switch (task.type) {
            case FLASHCARD: return getString(R.string.daily_task_label, getString(R.string.daily_flashcard), task.targetId);
            case QUIZ: return getString(R.string.daily_task_label, getString(R.string.daily_quiz), task.targetId);
            default:
                int mode = task.storyMode == null ? R.string.daily_either_mode
                        : task.storyMode == stu.edu.vn.improveyoureng.data.model.Story.Mode.EASY ? R.string.daily_easy : R.string.daily_hard;
                return task.targetTitle == null ? getString(R.string.daily_task_story, task.targetId, getString(mode))
                        : getString(R.string.daily_story_title, task.targetTitle, getString(mode));
        }
    }

    private void open(DailyPlan.Task task) {
        if (!DailyUi.owns(this)) return;
        long owner = DailyUi.owner(this);
        switch (task.type) {
            case FLASHCARD:
                startActivity(FlashcardIntroActivity.intent(this, task.targetId, taskLabel(task)));
                break;
            case QUIZ:
                startActivity(QuizIntroActivity.intent(this, owner, task.topicId, task.targetId));
                break;
            case STORY:
                startActivity(StoryReadActivity.intent(this, owner, task.topicId,
                        task.targetId, task.storyMode));
                break;
        }
    }
}
