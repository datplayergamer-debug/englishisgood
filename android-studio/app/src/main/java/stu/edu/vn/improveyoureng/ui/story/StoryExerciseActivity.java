package stu.edu.vn.improveyoureng.ui.story;

import android.os.Bundle;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.BuildConfig;
import stu.edu.vn.improveyoureng.data.local.StoryDraftStore;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryExerciseActivity extends AppCompatActivity {
    private StoryExerciseViewModel model;
    private Story.Exercise exercise;
    private Story.Mode mode;
    private EditText input;
    private RadioGroup bank;
    private boolean binding;

    public long draftOwner() {
        return getIntent().getLongExtra(StoryUi.OWNER, -1);
    }

    public Intent resumeDraftIntent() {
        return StoryUi.intent(this, StoryExerciseActivity.class, draftOwner(),
                getIntent().getLongExtra(StoryUi.TOPIC, -1), getIntent().getLongExtra(StoryUi.STORY, -1))
                .putExtra(StoryUi.MODE, getIntent().getStringExtra(StoryUi.MODE));
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        ((TopicApplication) getApplication()).studyInteraction(this);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!StoryUi.prepare(this, R.layout.activity_story_exercise)) return;
        String raw = getIntent().getStringExtra(StoryUi.MODE);
        if (!Story.Mode.EASY.name().equals(raw) && !Story.Mode.HARD.name().equals(raw)) {
            finish();
            return;
        }
        mode = Story.Mode.valueOf(raw);
        model = new ViewModelProvider(this).get(StoryExerciseViewModel.class);
        input = findViewById(R.id.story_answer);
        bank = findViewById(R.id.story_bank);
        input.setVisibility(mode == Story.Mode.HARD ? View.VISIBLE : View.GONE);
        bank.setVisibility(mode == Story.Mode.EASY ? View.VISIBLE : View.GONE);
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_NEXT || exercise == null) return false;
            View next = findViewById(R.id.story_next);
            if (next.isEnabled()) next.performClick();
            else findViewById(R.id.story_check).performClick();
            return true;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!binding && exercise != null) save(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        bank.setOnCheckedChangeListener((group, checked) -> {
            RadioButton selected = group.findViewById(checked);
            if (!binding && selected != null) save(selected.getText().toString());
        });
        findViewById(R.id.story_clear).setOnClickListener(view -> {
            save("");
            render();
        });
        findViewById(R.id.story_previous).setOnClickListener(view -> move(-1));
        findViewById(R.id.story_next).setOnClickListener(view -> move(1));
        long storyId = StoryUi.id(this, StoryUi.STORY);
        long topic = StoryUi.id(this, StoryUi.TOPIC);
        long owner = StoryUi.id(this, StoryUi.OWNER);
        var app = StoryUi.app(this);
        var repo = app.getStoryRepository();
        model.start(new StoryDraftStore(app.getNoBackupFilesDir(), BuildConfig.API_BASE_URL,
                owner, topic, storyId, mode), repo, () -> app.currentUserId() == owner, owner, storyId, mode);
        var manager = getSupportFragmentManager();
        manager.setFragmentResultListener(StorySubmitDialog.REQUEST, this, (key, result) -> {
            if (exercise != null) model.submit(exercise);
        });
        findViewById(R.id.story_check).setOnClickListener(view -> {
            if (manager.findFragmentByTag(StorySubmitDialog.REQUEST) == null) {
                StorySubmitDialog.create(model.emptyCount(exercise)).showNow(manager, StorySubmitDialog.REQUEST);
            }
        });
        findViewById(R.id.story_resend).setOnClickListener(view -> {
            Story.Result result = model.receipt;
            if (result == null) model.send();
            else openResult(owner, topic, result);
        });
        model.result.observe(this, result -> {
            if (result != null) {
                model.result.setValue(null);
                openResult(owner, topic, result);
            }
        });
        model.status.observe(this, ignored -> renderStatus());
        model.loaded.observe(this, loaded -> {
            if (loaded && !model.pending()) loadExercise(repo, storyId);
            else renderStatus();
        });
        findViewById(R.id.story_retry_draft).setOnClickListener(view -> model.load());
    }

    private void openResult(long owner, long topic, Story.Result result) {
        if (!StoryUi.owns(this)) return;
        startActivity(StoryResultActivity.intent(this, owner, result).putExtra(StoryUi.TOPIC, topic));
    }

    private void renderStatus() {
        if (!StoryUi.owns(this)) {
            finish();
            return;
        }
        boolean loaded = Boolean.TRUE.equals(model.loaded.getValue());
        boolean pending = model.pending();
        findViewById(R.id.story_content).setVisibility(exercise != null && !pending && !model.busy ? View.VISIBLE : View.GONE);
        if (pending || model.loadFailed || !loaded) {
            findViewById(R.id.quiz_loading).setVisibility(!loaded && !model.loadFailed ? View.VISIBLE : View.GONE);
            findViewById(R.id.error_state).setVisibility(View.GONE);
        }
        var status = (TextView) findViewById(R.id.story_submission_status);
        status.setText(model.error != null ? (pending ? getString(R.string.story_pending) + "\n" : "") + model.error : model.busy ? getString(R.string.story_sending)
                : pending ? getString(model.receipt == null ? R.string.story_pending : R.string.story_received) : "");
        status.setVisibility(status.length() == 0 ? View.GONE : View.VISIBLE);
        var resend = (TextView) findViewById(R.id.story_resend);
        resend.setVisibility(pending && !model.busy ? View.VISIBLE : View.GONE);
        resend.setText(model.receipt == null ? R.string.story_resend : R.string.story_result);
        findViewById(R.id.story_retry_draft).setVisibility(model.loadFailed ? View.VISIBLE : View.GONE);
    }

    private void loadExercise(stu.edu.vn.improveyoureng.data.repository.StoryRepository repo, long storyId) {
        StoryUi.<Story.Exercise>read(this, callback -> repo.exercise(storyId, mode, callback)).state.observe(this, value -> {
            if (!StoryUi.render(this, value)) return;
            exercise = value.data;
            model.index = Math.min(model.index, exercise.blanks.size() - 1);
            binding = true;
            bank.removeAllViews();
            for (String word : exercise.wordBank) {
                var option = new RadioButton(this);
                option.setId(View.generateViewId());
                option.setText(word);
                option.setMinHeight((int) (48 * getResources().getDisplayMetrics().density));
                bank.addView(option, new RadioGroup.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            render();
            renderStatus();
        });
    }

    private void move(int delta) {
        model.index += delta;
        model.saveDraft();
        render();
    }

    private void save(String text) {
        model.answer(exercise.blanks.get(model.index), text);
        model.saveDraft();
        renderPassage();
    }

    private void render() {
        binding = true;
        String text = model.answer(exercise.blanks.get(model.index));
        if (mode == Story.Mode.HARD) {
            input.setText(text);
            input.setSelection(text.length());
        } else {
            bank.clearCheck();
            for (int index = 0; index < bank.getChildCount(); index++) {
                RadioButton option = (RadioButton) bank.getChildAt(index);
                if (text.contentEquals(option.getText())) {
                    bank.check(option.getId());
                    break;
                }
            }
        }
        ((TextView) findViewById(R.id.story_progress)).setText(
                getString(R.string.story_progress, model.index + 1, exercise.blanks.size()));
        findViewById(R.id.story_previous).setEnabled(model.index > 0);
        findViewById(R.id.story_next).setEnabled(model.index + 1 < exercise.blanks.size());
        renderPassage();
        binding = false;
    }

    private void renderPassage() {
        ((TextView) findViewById(R.id.story_text)).setText(model.passage(exercise));
    }
}
