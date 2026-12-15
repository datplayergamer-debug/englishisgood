package stu.edu.vn.improveyoureng.ui.story;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ClickableSpan;
import android.text.method.LinkMovementMethod;
import android.view.View;
import androidx.annotation.NonNull;
import stu.edu.vn.improveyoureng.ui.notebook.WordDetailActivity;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.common.LoadState;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryReadActivity extends AppCompatActivity {
    private long selectedStory = -1;

    public static Intent randomIntent(Context context, long owner, long topic) {
        return intent(context, owner, topic, -1, null);
    }
    @Override public void onUserInteraction() {
        super.onUserInteraction();
        ((TopicApplication) getApplication()).studyInteraction(this);
    }

    public static Intent intent(Context context, long owner, long topic, long story, Story.Mode mode) {
        var intent = StoryUi.intent(context, StoryReadActivity.class, owner, topic, story);
        if (mode != null) intent.putExtra(StoryUi.MODE, mode.name());
        return intent;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!StoryUi.prepare(this, R.layout.activity_story_read)) return;
        ViewCompat.setAccessibilityHeading(findViewById(R.id.story_translation_heading), true);
        long owner = StoryUi.id(this, StoryUi.OWNER);
        long topic = StoryUi.id(this, StoryUi.TOPIC);
        long story = state == null ? StoryUi.id(this, StoryUi.STORY)
                : state.getLong(StoryUi.STORY, -1);
        selectedStory = story;
        var repo = StoryUi.app(this).getStoryRepository();
        getSupportFragmentManager().setFragmentResultListener(StoryModeDialogFragment.REQUEST, this, (key, result) ->
                startActivity(StoryUi.intent(this, StoryExerciseActivity.class, owner, topic, selectedStory)
                        .putExtra(StoryUi.MODE, result.getString(StoryUi.MODE))));
        findViewById(R.id.story_choose_mode).setOnClickListener(view -> {
            String required = getIntent().getStringExtra(StoryUi.MODE);
            if (required != null) {
                startActivity(StoryUi.intent(this, StoryExerciseActivity.class, owner, topic, selectedStory)
                        .putExtra(StoryUi.MODE, required));
                return;
            }
            var manager = getSupportFragmentManager();
            if (manager.findFragmentByTag(StoryModeDialogFragment.REQUEST) == null) {
                TextView heading = findViewById(R.id.story_heading);
                StoryModeDialogFragment.forStory(heading.getText()).showNow(manager, StoryModeDialogFragment.REQUEST);
            }
        });
        StoryUi.<Story.Reading>read(this, callback -> story > 0
                ? repo.read(topic, story, callback) : repo.readRandom(topic, callback)).state.observe(this, value -> {
            if (!StoryUi.owns(this)) {
                finish();
                return;
            }
            boolean empty = value.error != null && "STORY_EMPTY".equals(value.error.code);
            findViewById(R.id.story_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
            if (empty) {
                LoadState.render(findViewById(R.id.main), false, null);
                findViewById(R.id.story_content).setVisibility(View.GONE);
                return;
            }
            if (!StoryUi.render(this, value)) return;
            selectedStory = value.data.summary.id;
            ((TextView) findViewById(R.id.story_heading)).setText(value.data.summary.title);
            var text = new SpannableString(value.data.content);
            for (var keyword : value.data.keywords) {
                text.setSpan(new ClickableSpan() {
                    @Override public void onClick(@NonNull View view) {
                        if (StoryUi.owns(StoryReadActivity.this)) {
                            startActivity(WordDetailActivity.intent(StoryReadActivity.this, topic, keyword.vocabularyId));
                        }
                    }
                }, keyword.start, keyword.end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            TextView passage = findViewById(R.id.story_text);
            passage.setText(text);
            passage.setMovementMethod(LinkMovementMethod.getInstance());
            TextView translation = findViewById(R.id.story_translation);
            translation.setText(value.data.translationVi.isBlank()
                    ? getString(R.string.story_translation_missing) : value.data.translationVi);
        });
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong(StoryUi.STORY, selectedStory);
    }
}
