package stu.edu.vn.improveyoureng.ui.flashcard;

import android.content.Intent;
import stu.edu.vn.improveyoureng.ui.notebook.NotebookViewModel;
import stu.edu.vn.improveyoureng.ui.notebook.NotebookSaveControls;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

public final class FlashcardActivity extends AppCompatActivity {
    private boolean navigating;
    private TtsHelper tts;
    private Vocabulary currentWord;
    private NotebookViewModel notebook;

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        ((TopicApplication) getApplication()).studyInteraction(this);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flashcard);
        FlashcardUi.prepare(this);
        tts = ((TopicApplication) getApplication()).createTtsHelper(this::renderTts);
        renderTts(tts.getStatus());
        findViewById(R.id.flashcard_speak).setOnClickListener(v -> {
            if (currentWord != null) tts.speak(currentWord.word);
        });
        notebook = new ViewModelProvider(this, NotebookViewModel.factory(
                ((TopicApplication) getApplication()).getNotebookRepository())).get(NotebookViewModel.class);
        NotebookSaveControls save = new NotebookSaveControls(
                findViewById(R.id.main), this, notebook);
        long topicId = getIntent().getLongExtra(FlashcardIntroActivity.TOPIC_ID, -1);
        String name = getIntent().getStringExtra(FlashcardIntroActivity.TOPIC_NAME);
        TopicApplication app = (TopicApplication) getApplication();
        FlashcardViewModel model = new ViewModelProvider(this, FlashcardViewModel.factory(
                app.getTopicRepository(), topicId, app.getDailyRepository(), app::currentUserId)).get(FlashcardViewModel.class);
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        findViewById(R.id.flashcard_flip).setOnClickListener(v -> model.flip());
        findViewById(R.id.flashcard_previous).setOnClickListener(v -> model.previous());
        findViewById(R.id.flashcard_next).setOnClickListener(v -> model.next());
        model.getState().observe(this, state -> {
            FlashcardUi.renderData(this, state.data);
            if (state.data.status != ListUiState.Status.CONTENT) {
                currentWord = null;
                save.setWord(null);
                tts.stop();
                return;
            }
            if (state.completed) {
                currentWord = null;
                save.setWord(null);
                tts.stop();
                findViewById(R.id.flashcard_next).setEnabled(false);
                if (model.confirmationError.getValue() == null) model.confirmCompletion();
                return;
            }
            Vocabulary word = state.data.items.get(state.index);
            if (currentWord != null && currentWord.id != word.id) tts.stop();
            currentWord = word;
            save.setWord(word);
            ((TextView) findViewById(R.id.flashcard_progress)).setText(getString(R.string.flashcard_progress,
                    state.index + 1, state.data.items.size(), name == null ? getString(R.string.topic_detail) : name));
            LinearProgressIndicator progress = findViewById(R.id.flashcard_progress_bar);
            progress.setMax(state.data.items.size());
            progress.setProgress(state.index + 1);
            ((TextView) findViewById(R.id.flashcard_face)).setText(state.back ? R.string.flashcard_back : R.string.flashcard_front);
            ((TextView) findViewById(R.id.flashcard_word)).setText(state.back ? word.meaningVi : word.word);
            ((TextView) findViewById(R.id.flashcard_phonetic)).setText(word.phonetic);
            ((TextView) findViewById(R.id.flashcard_example)).setText(word.exampleEn);
            findViewById(R.id.flashcard_example).setVisibility(state.back ? View.VISIBLE : View.GONE);
            ((TextView) findViewById(R.id.flashcard_translation)).setText(word.exampleVi);
            findViewById(R.id.flashcard_translation).setVisibility(state.back && word.exampleVi != null ? View.VISIBLE : View.GONE);
            ((TextView) findViewById(R.id.flashcard_flip)).setText(state.back ? R.string.flashcard_flip_front : R.string.flashcard_flip);
            findViewById(R.id.flashcard_previous).setEnabled(state.index > 0);
            ((TextView) findViewById(R.id.flashcard_next)).setText(state.index == state.data.items.size() - 1
                    ? R.string.flashcard_finish : R.string.flashcard_next);
        });
        model.confirmationError.observe(this, error -> {
            if (error == null || navigating) return;
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.daily_flashcard_unconfirmed)
                    .setMessage(error.message)
                    .setPositiveButton(R.string.retry, (dialog, which) -> model.confirmCompletion())
                    .setNegativeButton(R.string.daily_flashcard_offline, (dialog, which) -> model.acceptUnconfirmed())
                    .setCancelable(false)
                    .show();
        });
        model.confirmed.observe(this, recorded -> {
            if (navigating) return;
            navigating = true;
            if (!recorded && app.currentUserId() > 0) {
                android.widget.Toast.makeText(this, R.string.daily_flashcard_unconfirmed, android.widget.Toast.LENGTH_LONG).show();
            }
            Intent result = FlashcardIntroActivity.intent(this, topicId, name)
                    .setClass(this, FlashcardResultActivity.class)
                    .putExtra(FlashcardResultActivity.TOTAL, model.getState().getValue().data.items.size());
            startActivity(result);
            finish();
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

    @Override protected void onStop() {
        if (tts != null) tts.stop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (tts != null) tts.close();
        super.onDestroy();
    }
}
