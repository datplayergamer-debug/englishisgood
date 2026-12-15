package stu.edu.vn.improveyoureng.ui.quiz;

import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Collections;
import java.util.UUID;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.QuizResult;

public final class QuizReviewActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UUID attemptId = QuizUi.attemptId(this);
        if (attemptId == null || !QuizUi.hasOwner(this)) {
            finish();
            return;
        }
        setContentView(R.layout.activity_quiz_review);
        QuizUi.prepare(this);
        TopicApplication app = (TopicApplication) getApplication();
        RemoteReadViewModel<QuizResult> model = QuizUi.readModel(this,
                callback -> app.getQuizRepository().attempt(attemptId, callback));
        RecyclerView list = findViewById(R.id.quiz_review_list);
        QuizReviewAdapter adapter = new QuizReviewAdapter();
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter.setStateRestorationPolicy(RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        list.setAdapter(adapter);
        findViewById(R.id.retry_button).setOnClickListener(view -> model.load());
        model.state.observe(this, state -> {
            boolean ready = QuizUi.renderRead(this, state);
            adapter.replaceRows(ready ? state.data.review : Collections.emptyList());
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!QuizUi.hasOwner(this)) finish();
    }

}
