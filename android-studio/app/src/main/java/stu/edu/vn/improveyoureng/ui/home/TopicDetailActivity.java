package stu.edu.vn.improveyoureng.ui.home;

import android.content.Context;
import stu.edu.vn.improveyoureng.ui.notebook.WordDetailActivity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.ui.flashcard.FlashcardIntroActivity;
import stu.edu.vn.improveyoureng.ui.quiz.QuizIntroActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryReadActivity;

public final class TopicDetailActivity extends AppCompatActivity {
    private static final String TOPIC_ID = "topicId";
    private static final String TOPIC_NAME = "topicName";
    private static final String TOPIC_DESCRIPTION = "topicDescription";

    public static Intent intent(Context context, Topic topic) {
        return new Intent(context, TopicDetailActivity.class)
                .putExtra(TOPIC_ID, topic.id).putExtra(TOPIC_NAME, topic.name)
                .putExtra(TOPIC_DESCRIPTION, topic.description);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_topic_detail);
        View root = findViewById(R.id.main);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.detail_name), true);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.vocabulary_heading), true);
        WindowInsetsControllerCompat systemBars = new WindowInsetsControllerCompat(getWindow(), root);
        systemBars.setAppearanceLightStatusBars(true);
        systemBars.setAppearanceLightNavigationBars(true);
        int horizontalPadding = root.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(horizontalPadding + bars.left, bars.top, horizontalPadding + bars.right, bars.bottom);
            return insets;
        });
        String name = getIntent().getStringExtra(TOPIC_NAME);
        ((TextView) findViewById(R.id.detail_name)).setText(name == null ? getString(R.string.topic_detail) : name);
        String description = getIntent().getStringExtra(TOPIC_DESCRIPTION);
        TextView descriptionView = findViewById(R.id.detail_description);
        descriptionView.setText(description);
        descriptionView.setVisibility(description == null || description.trim().isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.back_button).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        TopicApplication application = (TopicApplication) getApplication();
        TopicDetailViewModel viewModel = new ViewModelProvider(this, TopicDetailViewModel.factory(
                application.getTopicRepository(), getIntent().getLongExtra(TOPIC_ID, -1))).get(TopicDetailViewModel.class);
        findViewById(R.id.open_flashcards).setOnClickListener(v -> startActivity(FlashcardIntroActivity.intent(
                this, getIntent().getLongExtra(TOPIC_ID, -1), name)));
        findViewById(R.id.open_quizzes).setOnClickListener(v -> startActivity(QuizIntroActivity.intent(
                this, application.currentUserId(), getIntent().getLongExtra(TOPIC_ID, -1))));
        findViewById(R.id.open_stories).setOnClickListener(v -> startActivity(StoryReadActivity.randomIntent(
                this, application.currentUserId(), getIntent().getLongExtra(TOPIC_ID, -1))));
        RecyclerView list = findViewById(R.id.vocabulary_list);
        VocabularyAdapter adapter = new VocabularyAdapter(word -> startActivity(
                WordDetailActivity.intent(this, word)));
        list.setLayoutManager(new LinearLayoutManager(this));
        list.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        list.setAdapter(adapter);
        findViewById(R.id.retry_button).setOnClickListener(v -> viewModel.load());
        viewModel.getState().observe(this, state -> {
            findViewById(R.id.loading_state).setVisibility(state.status == ListUiState.Status.LOADING ? View.VISIBLE : View.GONE);
            findViewById(R.id.empty_state).setVisibility(state.status == ListUiState.Status.EMPTY ? View.VISIBLE : View.GONE);
            findViewById(R.id.error_state).setVisibility(state.status == ListUiState.Status.ERROR ? View.VISIBLE : View.GONE);
            findViewById(R.id.state_scroll).setVisibility(state.status == ListUiState.Status.CONTENT ? View.GONE : View.VISIBLE);
            list.setVisibility(state.status == ListUiState.Status.CONTENT ? View.VISIBLE : View.GONE);
            TextView count = findViewById(R.id.detail_count);
            count.setVisibility(state.status == ListUiState.Status.CONTENT || state.status == ListUiState.Status.EMPTY ? View.VISIBLE : View.GONE);
            count.setText(getString(R.string.word_count, state.items.size()));
            if (state.error != null) ((TextView) findViewById(R.id.error_message)).setText(state.error.message);
            adapter.submitList(state.items);
            findViewById(R.id.open_flashcards).setVisibility(state.status == ListUiState.Status.CONTENT ? View.VISIBLE : View.GONE);
        });
    }
}
