package stu.edu.vn.improveyoureng.ui.quiz;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.Quiz;

public final class QuizIntroActivity extends AppCompatActivity {
    private static final String SELECTED_QUIZ = "selectedQuiz";
    private static final String OPENED_PLAY = "openedPlay";
    private boolean opening;
    private QuizViewModel model;

    public static android.content.Intent intent(android.content.Context context, long owner, long topic) {
        return intent(context, owner, topic, -1);
    }

    public static android.content.Intent intent(android.content.Context context, long owner, long topic, long quiz) {
        return QuizUi.intent(context, QuizIntroActivity.class, owner, topic, quiz);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long owner = getIntent().getLongExtra(QuizUi.OWNER, -1);
        long topicId = getIntent().getLongExtra(QuizUi.TOPIC, -1);
        long quizId = savedInstanceState == null ? getIntent().getLongExtra(QuizUi.QUIZ, -1)
                : savedInstanceState.getLong(SELECTED_QUIZ, -1);
        opening = savedInstanceState != null && savedInstanceState.getBoolean(OPENED_PLAY);
        if (topicId <= 0 || !QuizUi.hasOwner(this)) {
            finish();
            return;
        }
        setContentView(R.layout.activity_quiz_intro);
        QuizUi.prepare(this);
        TopicApplication app = (TopicApplication) getApplication();
        model = QuizUi.model(this, QuizViewModel.class,
                () -> new QuizViewModel(app.getQuizRepository(), app.getQuizDraftStore(), owner, topicId, quizId, true));
        MaterialButton start = findViewById(R.id.quiz_start);
        start.setOnClickListener(v -> {
            if (!opening) model.start();
        });
        findViewById(R.id.retry_button).setOnClickListener(v -> {
            if (model.state().getValue().draft == null) model.load();
            else model.start();
        });
        model.state().observe(this, state -> {
            if (!QuizUi.hasOwner(this)) return;
            findViewById(R.id.quiz_loading).setVisibility(
                    state.draft == null && state.error == null && !state.empty ? View.VISIBLE : View.GONE);
            findViewById(R.id.quiz_empty).setVisibility(state.empty ? View.VISIBLE : View.GONE);
            findViewById(R.id.quiz_intro_content).setVisibility(state.draft == null ? View.GONE : View.VISIBLE);
            QuizUi.renderError(this, state.error);
            if (state.draft == null) return;
            Quiz.Summary summary = state.draft.quiz.summary;
            ((TextView) findViewById(R.id.quiz_intro_title)).setText(summary.title);
            ((TextView) findViewById(R.id.quiz_count)).setText(getString(R.string.quiz_intro_count, summary.questionCount));
            start.setEnabled(!state.saving);
            start.setText(state.draft.submitted ? R.string.quiz_restart
                    : state.saved ? R.string.quiz_resume : R.string.quiz_start);
            if (!opening && model.takePlay()) {
                opening = true;
                startActivity(QuizUi.intent(this, QuizActivity.class, owner, topicId, summary.id));
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (model != null) outState.putLong(SELECTED_QUIZ, model.quizId());
        outState.putBoolean(OPENED_PLAY, opening);
    }

    @Override protected void onResume() {
        super.onResume();
        if (model == null) return;
        if (!QuizUi.hasOwner(this)) {
            finish();
            return;
        }
        boolean returningFromPlay = opening;
        opening = false;
        QuizViewModel.State state = model.state().getValue();
        if (state == null || (returningFromPlay && !state.saving)) model.load();
    }
}
