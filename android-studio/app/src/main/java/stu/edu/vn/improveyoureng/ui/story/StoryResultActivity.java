package stu.edu.vn.improveyoureng.ui.story;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.Locale;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryResultActivity extends AppCompatActivity {
    public static Intent intent(Context context, long owner, Story.Result result) {
        return StoryUi.intent(context, StoryResultActivity.class, owner, -1, -1)
                .putExtra(StoryUi.RESULT, result);
    }

    public static Intent historyIntent(Context context, long owner, Story.HistoryItem item) {
        return StoryUi.intent(context, StoryResultActivity.class, owner, item.topicId, item.storyId)
                .putExtra("attempt", item.attemptId.toString()).putExtra("title", item.title)
                .putExtra(StoryUi.MODE, item.mode.name());
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!StoryUi.prepare(this, R.layout.activity_story_result)) return;
        Story.Result result = androidx.core.content.IntentCompat.getSerializableExtra(
                getIntent(), StoryUi.RESULT, Story.Result.class);
        if (result != null) {
            findViewById(R.id.story_content).setVisibility(android.view.View.VISIBLE);
            render(result);
            return;
        }
        String attempt = getIntent().getStringExtra("attempt");
        if (attempt == null) {
            finish();
            return;
        }
        var item = new Story.HistoryItem(java.util.UUID.fromString(attempt), StoryUi.id(this, StoryUi.TOPIC),
                StoryUi.id(this, StoryUi.STORY), getIntent().getStringExtra("title"),
                Story.Mode.valueOf(getIntent().getStringExtra(StoryUi.MODE)), null, null);
        ((TextView) findViewById(R.id.story_heading)).setText(item.title);
        var repository = StoryUi.app(this).getStoryRepository();
        StoryUi.<Story.Result>read(this, callback -> repository.attempt(item, callback)).state.observe(this, value -> {
            if (StoryUi.render(this, value)) render(value.data);
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!StoryUi.owns(this)) finish();
    }

    private void render(Story.Result result) {
        int correct = (int) result.review.stream().filter(item -> item.isCorrect).count();
        String score = String.format(Locale.forLanguageTag("vi-VN"), "%.2f", result.score);
        ((TextView) findViewById(R.id.story_score)).setText(getString(R.string.story_score, score));
        ((TextView) findViewById(R.id.story_progress)).setText(
                getString(R.string.story_result_count, correct, result.review.size()));
        findViewById(R.id.story_review).setOnClickListener(view -> startActivity(
                StoryUi.intent(this, StoryReviewActivity.class, StoryUi.id(this, StoryUi.OWNER),
                        StoryUi.id(this, StoryUi.TOPIC), -1)
                        .putExtra(StoryUi.RESULT, result)));
    }
}
