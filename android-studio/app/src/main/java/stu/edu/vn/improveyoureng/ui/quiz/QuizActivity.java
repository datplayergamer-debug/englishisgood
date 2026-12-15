package stu.edu.vn.improveyoureng.ui.quiz;

import android.app.Dialog;
import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;

public final class QuizActivity extends AppCompatActivity {
    private static final String CHECK_DIALOG = "quiz-check";
    private static final int[] OPTION_IDS = {R.id.quiz_option_a, R.id.quiz_option_b, R.id.quiz_option_c, R.id.quiz_option_d};
    private QuizViewModel model;
    private boolean rendering;
    private int renderedPosition = -1;
    private Quiz.Question renderedQuestion;

    public long draftOwner() {
        return getIntent().getLongExtra(QuizUi.OWNER, -1);
    }

    public Intent resumeDraftIntent() {
        return QuizUi.intent(this, QuizActivity.class, draftOwner(),
                getIntent().getLongExtra(QuizUi.TOPIC, -1), getIntent().getLongExtra(QuizUi.QUIZ, -1));
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        ((TopicApplication) getApplication()).studyInteraction(this);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long owner = getIntent().getLongExtra(QuizUi.OWNER, -1);
        long topicId = getIntent().getLongExtra(QuizUi.TOPIC, -1);
        long quizId = getIntent().getLongExtra(QuizUi.QUIZ, -1);
        if (topicId <= 0 || quizId <= 0 || !QuizUi.hasOwner(this)) {
            finish();
            return;
        }
        setContentView(R.layout.activity_quiz);
        QuizUi.prepare(this);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.quiz_prompt), true);
        TopicApplication app = (TopicApplication) getApplication();
        model = QuizUi.model(this, QuizViewModel.class,
                () -> new QuizViewModel(app.getQuizRepository(), app.getQuizDraftStore(), owner, topicId, quizId, false));
        RadioGroup options = findViewById(R.id.quiz_options);
        options.setOnCheckedChangeListener((group, checkedId) -> {
            if (rendering || renderedQuestion == null) return;
            for (int i = 0; i < OPTION_IDS.length; i++) {
                if (OPTION_IDS[i] == checkedId) model.select(String.valueOf(renderedQuestion.optionOrder.charAt(i)));
            }
        });
        findViewById(R.id.quiz_previous).setOnClickListener(v -> model.move(-1));
        findViewById(R.id.quiz_next).setOnClickListener(v -> model.move(1));
        findViewById(R.id.quiz_check).setOnClickListener(v -> check());
        findViewById(R.id.retry_button).setOnClickListener(v -> model.retry());
        findViewById(R.id.quiz_resend).setOnClickListener(v -> model.submit());
        findViewById(R.id.quiz_restart).setOnClickListener(v -> model.restart());
        findViewById(R.id.quiz_result_open).setOnClickListener(v -> openResult(model.state().getValue()));
        model.state().observe(this, this::render);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!QuizUi.hasOwner(this)) finish();
    }

    private void render(QuizViewModel.State state) {
        if (!QuizUi.hasOwner(this)) return;
        QuizDraft draft = state.draft;
        findViewById(R.id.quiz_loading).setVisibility(draft == null && state.error == null ? View.VISIBLE : View.GONE);
        boolean locked = draft != null && draft.attemptId != null;
        findViewById(R.id.quiz_play_content).setVisibility(draft == null || locked ? View.GONE : View.VISIBLE);
        findViewById(R.id.quiz_submission).setVisibility(locked ? View.VISIBLE : View.GONE);
        QuizUi.renderError(this, locked ? null : state.error);
        if (draft == null) return;
        if (locked) {
            text(R.id.quiz_heading).setText(draft.quiz.summary.title);
            text(R.id.quiz_submit_status).setText(draft.submitted ? R.string.quiz_submitted
                    : state.saving ? R.string.quiz_sending : R.string.quiz_pending);
            text(R.id.quiz_submit_error).setText(state.error == null ? ""
                    : "NETWORK_ERROR".equals(state.error.code) ? getString(R.string.quiz_submit_offline)
                    : state.error.message);
            findViewById(R.id.quiz_submit_error).setVisibility(state.error == null ? View.GONE : View.VISIBLE);
            findViewById(R.id.quiz_resend).setVisibility(!draft.submitted && !state.saving ? View.VISIBLE : View.GONE);
            findViewById(R.id.quiz_result_open).setVisibility(draft.submitted ? View.VISIBLE : View.GONE);
            View restart = findViewById(R.id.quiz_restart);
            restart.setVisibility(draft.submitted ? View.VISIBLE : View.GONE);
            restart.setEnabled(!state.saving);
            if (draft.submitted && model.takeResult()) openResult(state);
            return;
        }

        int total = draft.quiz.questions.size();
        int position = draft.position;
        Quiz.Question question = draft.quiz.questions.get(position);
        if (position != renderedPosition || question != renderedQuestion) {
            if (renderedPosition >= 0) findViewById(R.id.main).scrollTo(0, 0);
            text(R.id.quiz_heading).setText(draft.quiz.summary.title);
            text(R.id.quiz_position).setText(getString(R.string.quiz_position, position + 1, total));
            text(R.id.quiz_prompt).setText(question.prompt);
            LinearProgressIndicator progress = findViewById(R.id.quiz_progress);
            progress.setMax(total);
            progress.setProgress(position + 1);
            for (int index = 0; index < OPTION_IDS.length; index++) {
                RadioButton option = findViewById(OPTION_IDS[index]);
                option.setText(getString(R.string.quiz_option, String.valueOf(Quiz.KEYS.charAt(index)), question.optionTextAt(index)));
            }
            renderedPosition = position;
            renderedQuestion = question;
        }
        rendering = true;
        RadioGroup options = findViewById(R.id.quiz_options);
        String selected = draft.selections.get(position);
        if (selected == null) options.clearCheck();
        else options.check(OPTION_IDS[question.optionOrder.indexOf(selected)]);
        rendering = false;

        findViewById(R.id.quiz_previous).setEnabled(position > 0);
        boolean last = position == total - 1;
        findViewById(R.id.quiz_next).setVisibility(last ? View.GONE : View.VISIBLE);
        findViewById(R.id.quiz_check).setVisibility(last ? View.VISIBLE : View.GONE);
        findViewById(R.id.quiz_check).setEnabled(state.saved);
        text(R.id.quiz_answered).setText(getString(R.string.quiz_answered, draft.answeredCount(), total));
        text(R.id.quiz_save_status).setText(state.saving ? R.string.quiz_saving
                : state.saved ? R.string.quiz_draft_saved : R.string.quiz_draft_unsaved);
    }

    private void openResult(QuizViewModel.State state) {
        if (!QuizUi.hasOwner(this) || state == null || state.draft == null || !state.draft.submitted) return;
        startActivity(QuizResultActivity.intent(this, getIntent().getLongExtra(QuizUi.OWNER, -1), state.draft.attemptId));
    }

    private TextView text(int id) {
        return findViewById(id);
    }

    private void check() {
        QuizViewModel.State state = model.state().getValue();
        if (!QuizUi.hasOwner(this) || state == null || state.draft == null || state.draft.attemptId != null || !state.saved
                || getSupportFragmentManager().isStateSaved()
                || getSupportFragmentManager().findFragmentByTag(CHECK_DIALOG) != null) return;
        int blanks = state.draft.quiz.questions.size() - state.draft.answeredCount();
        CheckDialog dialog = new CheckDialog();
        Bundle args = new Bundle();
        args.putInt("blanks", blanks);
        dialog.setArguments(args);
        dialog.showNow(getSupportFragmentManager(), CHECK_DIALOG);
    }

    public static final class CheckDialog extends DialogFragment {
        @NonNull @Override public Dialog onCreateDialog(Bundle savedInstanceState) {
            int blanks = requireArguments().getInt("blanks");
            return new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.quiz_check)
                    .setMessage(blanks == 0 ? getString(R.string.quiz_check_complete) : getString(R.string.quiz_check_blanks, blanks))
                    .setNegativeButton(R.string.quiz_keep_editing, null)
                    .setNeutralButton(R.string.quiz_keep_draft, (dialog, button) -> requireActivity().finish())
                    .setPositiveButton(R.string.quiz_submit, (dialog, button) -> ((QuizActivity) requireActivity()).model.submit())
                    .create();
        }
    }
}
