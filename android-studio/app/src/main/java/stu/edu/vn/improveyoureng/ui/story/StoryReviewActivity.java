package stu.edu.vn.improveyoureng.ui.story;

import android.os.Bundle;
import android.widget.TextView;
import android.view.View;
import androidx.lifecycle.ViewModelProvider;
import java.util.HashMap;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.ui.notebook.NotebookViewModel;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.IntentCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryReviewActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!StoryUi.prepare(this, R.layout.activity_story_review)) return;
        Story.Result result = IntentCompat.getSerializableExtra(getIntent(), StoryUi.RESULT, Story.Result.class);
        if (result == null) {
            finish();
            return;
        }
        RecyclerView list = findViewById(R.id.story_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        var app = StoryUi.app(this);
        var notebook = new ViewModelProvider(this, NotebookViewModel.factory(app.getNotebookRepository()))
                .get(NotebookViewModel.class);
        var adapter = new StoryReviewAdapter(result.review, notebook);
        list.setAdapter(adapter);
        TextView message = findViewById(R.id.story_review_message);
        View retry = findViewById(R.id.story_review_retry);
        retry.setOnClickListener(view -> notebook.refresh());
        notebook.getState().observe(this, stateValue -> {
            adapter.notifyItemRangeChanged(0, adapter.getItemCount());
            var error = stateValue.writeError == null ? stateValue.data.error : stateValue.writeError;
            message.setText(error == null ? "" : error.message);
            retry.setVisibility(stateValue.data.error == null ? View.GONE : View.VISIBLE);
        });
        long topic = StoryUi.id(this, StoryUi.TOPIC);
        if (topic > 0) {
            StoryUi.<List<Vocabulary>>read(this, callback -> app.getTopicRepository().getVocabulary(topic,
                    new stu.edu.vn.improveyoureng.data.repository.TopicRepository.Callback<Vocabulary>() {
                        @Override public void onSuccess(List<Vocabulary> words) { callback.onSuccess(words); }
                        @Override public void onError(stu.edu.vn.improveyoureng.data.model.ApiError error) { callback.onError(error); }
                    })).state.observe(this, value -> {
                if (!StoryUi.owns(this)) return;
                findViewById(R.id.error_state).setVisibility(value.error == null ? View.GONE : View.VISIBLE);
                if (value.error != null) ((TextView) findViewById(R.id.error_message)).setText(value.error.message);
                if (value.data == null) return;
                var words = new HashMap<Long, Vocabulary>();
                value.data.forEach(word -> words.put(word.id, word));
                adapter.words(words);
                if (result.review.stream().anyMatch(item -> !item.isCorrect && !words.containsKey(item.vocabularyId))) {
                    message.setText(R.string.story_word_unavailable);
                }
            });
        }
    }
}
