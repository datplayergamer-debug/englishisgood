package stu.edu.vn.improveyoureng.ui.quiz;

import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.UUID;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.QuizResult;

public final class QuizResultActivity extends AppCompatActivity {
    public static Intent intent(Context context, long owner, UUID attemptId) {
        return new Intent(context, QuizResultActivity.class).putExtra(QuizUi.OWNER, owner)
                .putExtra(QuizUi.ATTEMPT, attemptId.toString());
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UUID attemptId = QuizUi.attemptId(this);
        if (attemptId == null || !QuizUi.hasOwner(this)) {
            finish();
            return;
        }
        setContentView(R.layout.activity_quiz_result);
        QuizUi.prepare(this);
        TopicApplication app = (TopicApplication) getApplication();
        long owner = getIntent().getLongExtra(QuizUi.OWNER, -1);
        RemoteReadViewModel<QuizResult> model = QuizUi.readModel(this,
                callback -> app.getQuizRepository().attempt(attemptId, callback));
        findViewById(R.id.retry_button).setOnClickListener(view -> model.load());
        findViewById(R.id.quiz_review_open).setOnClickListener(view -> {
            if (QuizUi.hasOwner(this)) startActivity(intent(this, owner, attemptId).setClass(this, QuizReviewActivity.class));
        });
        model.state.observe(this, state -> {
            boolean ready = QuizUi.renderRead(this, state);
            findViewById(R.id.quiz_result_content).setVisibility(ready ? View.VISIBLE : View.GONE);
            if (!ready) return;
            QuizResult.Summary result = state.data.summary;
            ((TextView) findViewById(R.id.quiz_result_title)).setText(result.title);
            ((TextView) findViewById(R.id.quiz_result_score)).setText(getString(R.string.quiz_score, QuizUi.score(result)));
            ((TextView) findViewById(R.id.quiz_result_correct)).setText(
                    getString(R.string.quiz_correct_count, result.correctCount, result.totalCount));
            ((TextView) findViewById(R.id.quiz_result_date)).setText(QuizUi.submittedAt(result));
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!QuizUi.hasOwner(this)) finish();
    }
}
