package stu.edu.vn.improveyoureng.ui.flashcard;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;
import stu.edu.vn.improveyoureng.ui.home.TopicDetailViewModel;

public final class FlashcardIntroActivity extends AppCompatActivity {
    static final String TOPIC_ID = "topicId";
    static final String TOPIC_NAME = "topicName";
    private boolean starting;

    public static Intent intent(Context context, long topicId, String name) {
        return new Intent(context, FlashcardIntroActivity.class).putExtra(TOPIC_ID, topicId).putExtra(TOPIC_NAME, name);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flashcard_intro);
        FlashcardUi.prepare(this);
        long topicId = getIntent().getLongExtra(TOPIC_ID, -1);
        String name = getIntent().getStringExtra(TOPIC_NAME);
        ((TextView) findViewById(R.id.flashcard_topic)).setText(name);
        TopicDetailViewModel model = new ViewModelProvider(this, TopicDetailViewModel.factory(
                ((TopicApplication) getApplication()).getTopicRepository(), topicId)).get(TopicDetailViewModel.class);
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        model.getState().observe(this, state -> {
            FlashcardUi.renderData(this, state);
            ((TextView) findViewById(R.id.flashcard_count)).setText(getString(R.string.flashcard_intro_count, state.items.size()));
        });
        findViewById(R.id.flashcard_start).setOnClickListener(v -> {
            if (starting || model.getState().getValue() == null
                    || model.getState().getValue().status != ListUiState.Status.CONTENT) return;
            starting = true;
            startActivity(intent(this, topicId, name).setClass(this, FlashcardActivity.class));
        });
    }

    @Override protected void onResume() {
        super.onResume();
        starting = false;
    }
}
