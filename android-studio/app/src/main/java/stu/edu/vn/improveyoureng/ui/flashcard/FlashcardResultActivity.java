package stu.edu.vn.improveyoureng.ui.flashcard;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.ui.home.TopicDetailActivity;

public final class FlashcardResultActivity extends AppCompatActivity {
    static final String TOTAL = "total";
    private boolean navigating;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long topicId = getIntent().getLongExtra(FlashcardIntroActivity.TOPIC_ID, -1);
        String name = getIntent().getStringExtra(FlashcardIntroActivity.TOPIC_NAME);
        int total = getIntent().getIntExtra(TOTAL, 0);
        if (topicId <= 0 || total <= 0) { finish(); return; }
        setContentView(R.layout.activity_flashcard_result);
        FlashcardUi.prepare(this);
        ((TextView) findViewById(R.id.flashcard_result_count)).setText(getString(R.string.flashcard_result_count, total));
        findViewById(R.id.flashcard_again).setOnClickListener(v -> {
            if (navigating) return;
            navigating = true;
            startActivity(FlashcardIntroActivity.intent(this, topicId, name).setClass(this, FlashcardActivity.class));
            finish();
        });
        findViewById(R.id.flashcard_to_topic).setOnClickListener(v -> {
            if (navigating) return;
            navigating = true;
            startActivity(TopicDetailActivity.intent(this, new Topic(topicId,
                    name == null ? getString(R.string.topic_detail) : name, null, total))
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
    }
}
