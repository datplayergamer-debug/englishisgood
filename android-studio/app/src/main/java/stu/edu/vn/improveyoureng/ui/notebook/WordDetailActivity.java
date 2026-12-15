package stu.edu.vn.improveyoureng.ui.notebook;

import android.content.Context;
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
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

public final class WordDetailActivity extends AppCompatActivity {
    private static final String TOPIC_ID = "topicId", WORD_ID = "wordId";
    private TtsHelper tts;
    private Vocabulary currentWord;
    private NotebookViewModel notebook;
    public static Intent intent(Context context, Vocabulary word) {
        return intent(context, word.topicId, word.id);
    }

    public static Intent intent(Context context, long topicId, long wordId) {
        return new Intent(context, WordDetailActivity.class).putExtra(TOPIC_ID, topicId).putExtra(WORD_ID, wordId);
    }
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this); setContentView(R.layout.activity_word_detail);
        View root = findViewById(R.id.main);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(getWindow(), root);
        bars.setAppearanceLightStatusBars(true); bars.setAppearanceLightNavigationBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets system = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int padding = getResources().getDimensionPixelSize(R.dimen.screen_padding);
            view.setPadding(padding + system.left, system.top, padding + system.right, system.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(findViewById(R.id.word_detail_heading), true);
        findViewById(R.id.back_button).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        TopicApplication app = (TopicApplication) getApplication();
        notebook = new ViewModelProvider(this, NotebookViewModel.factory(app.getNotebookRepository())).get(NotebookViewModel.class);
        NotebookSaveControls save = new NotebookSaveControls(root, this, notebook);
        tts = app.createTtsHelper(this::renderTts); renderTts(tts.getStatus());
        findViewById(R.id.flashcard_speak).setOnClickListener(v -> { if (currentWord != null) tts.speak(currentWord.word); });
        WordDetailViewModel model = new ViewModelProvider(this, WordDetailViewModel.factory(app.getTopicRepository(),
                getIntent().getLongExtra(TOPIC_ID, -1), getIntent().getLongExtra(WORD_ID, -1))).get(WordDetailViewModel.class);
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        model.getState().observe(this, state -> {
            boolean content = state.status == ListUiState.Status.CONTENT;
            findViewById(R.id.word_detail_content).setVisibility(content ? View.VISIBLE : View.GONE);
            findViewById(R.id.loading_state).setVisibility(state.status == ListUiState.Status.LOADING ? View.VISIBLE : View.GONE);
            findViewById(R.id.error_state).setVisibility(state.status == ListUiState.Status.ERROR ? View.VISIBLE : View.GONE);
            if (state.error != null) ((TextView) findViewById(R.id.error_message)).setText(state.error.message);
            currentWord = content ? state.items.get(0) : null;
            save.setWord(currentWord);
            if (!content) { tts.stop(); return; }
            ((TextView) findViewById(R.id.word)).setText(currentWord.word);
            ((TextView) findViewById(R.id.phonetic)).setText(currentWord.phonetic);
            ((TextView) findViewById(R.id.meaning)).setText(currentWord.meaningVi);
            ((TextView) findViewById(R.id.example_en)).setText(currentWord.exampleEn);
            ((TextView) findViewById(R.id.example_vi)).setText(currentWord.exampleVi);
            findViewById(R.id.example_vi).setVisibility(currentWord.exampleVi == null ? View.GONE : View.VISIBLE);
        });
    }
    private void renderTts(TtsHelper.Status status) {
        boolean waiting = status == TtsHelper.Status.INITIALIZING;
        TextView button = findViewById(R.id.flashcard_speak);
        button.setEnabled(!waiting && status != TtsHelper.Status.UNAVAILABLE);
        button.setText(waiting ? R.string.tts_preparing : R.string.tts_speak);
        TextView message = findViewById(R.id.flashcard_tts_status);
        int text = R.string.tts_ready;
        if (waiting) text = R.string.tts_preparing;
        else if (status == TtsHelper.Status.SPEAKING) text = R.string.tts_speaking;
        else if (status == TtsHelper.Status.UNAVAILABLE) text = R.string.tts_unavailable;
        else if (status == TtsHelper.Status.PLAYBACK_ERROR) text = R.string.tts_playback_error;
        message.setText(text);
        message.setTextColor(androidx.core.content.ContextCompat.getColor(this,
                status == TtsHelper.Status.UNAVAILABLE || status == TtsHelper.Status.PLAYBACK_ERROR
                        ? R.color.orange : R.color.text_secondary));
    }

    @Override protected void onResume() { super.onResume(); if (notebook != null) notebook.refresh(); }
    @Override protected void onStop() { if (tts != null) tts.stop(); super.onStop(); }
    @Override protected void onDestroy() { if (tts != null) tts.close(); super.onDestroy(); }
}
