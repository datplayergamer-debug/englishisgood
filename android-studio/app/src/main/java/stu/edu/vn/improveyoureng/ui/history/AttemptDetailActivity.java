package stu.edu.vn.improveyoureng.ui.history;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ConcatAdapter;
import java.util.Collections;
import java.util.UUID;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary;
import stu.edu.vn.improveyoureng.ui.quiz.QuizReviewAdapter;
import stu.edu.vn.improveyoureng.ui.story.StoryReviewAdapter;

import static stu.edu.vn.improveyoureng.ui.history.AttemptHistoryActivity.*;

public final class AttemptDetailActivity extends AppCompatActivity {
    private static final String ID = "attemptId";
    private static final String TYPE = "attemptType";

    static Intent intent(Context context, long owner, AttemptSummary item) {
        return new Intent(context, AttemptDetailActivity.class).putExtra(OWNER, owner)
                .putExtra(ID, item.id.toString()).putExtra(TYPE, item.type.name());
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        var app = (TopicApplication) getApplication();
        long owner = getIntent().getLongExtra(OWNER, -1);
        String rawId = getIntent().getStringExtra(ID);
        String rawType = getIntent().getStringExtra(TYPE);
        if (!owns(app, owner) || rawId == null || rawType == null) {
            finish();
            return;
        }
        UUID id;
        AttemptSummary.Type type;
        try {
            id = UUID.fromString(rawId);
            type = AttemptSummary.Type.valueOf(rawType);
        } catch (IllegalArgumentException invalid) {
            finish();
            return;
        }

        var list = prepare(this, R.layout.activity_attempt_detail);
        var header = new AttemptHistoryAdapter(null);
        var quiz = new QuizReviewAdapter();
        var story = new StoryReviewAdapter(Collections.emptyList(), null);
        list.setAdapter(new ConcatAdapter(header, quiz, story));
        var model = model(this, AttemptDetailViewModel.class, () -> new AttemptDetailViewModel(
                () -> owns(app, owner), app.getAttemptHistoryRepository(), type, id));
        findViewById(R.id.retry_button).setOnClickListener(view -> model.load());
        model.state.observe(this, state -> {
            if (!owns(app, owner)) return;
            render(this, state);
            var detail = state.data;
            header.submitList(detail == null ? null : Collections.singletonList(detail.summary), () -> {
                quiz.replaceRows(detail == null || detail.quiz == null ? Collections.emptyList() : detail.quiz.review);
                story.replaceRows(detail == null || detail.story == null ? Collections.emptyList() : detail.story.review);
            });
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!owns((TopicApplication) getApplication(), getIntent().getLongExtra(OWNER, -1))) finish();
    }
}
