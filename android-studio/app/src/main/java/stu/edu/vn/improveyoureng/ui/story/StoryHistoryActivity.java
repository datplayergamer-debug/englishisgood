package stu.edu.vn.improveyoureng.ui.story;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryHistoryActivity extends AppCompatActivity {
    public static Intent intent(Context context, long owner) {
        return StoryUi.intent(context, StoryHistoryActivity.class, owner, -1, -1);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!StoryUi.prepare(this, R.layout.activity_story_history)) return;
        long owner = StoryUi.id(this, StoryUi.OWNER);
        var repo = StoryUi.app(this).getStoryRepository();
        var adapter = new StoryHistoryAdapter(item -> {
            if (StoryUi.owns(this)) startActivity(StoryResultActivity.historyIntent(this, owner, item));
        });
        RecyclerView list = findViewById(R.id.story_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        StoryUi.<List<Story.HistoryItem>>read(this, repo::history).state.observe(this, value -> {
            if (!StoryUi.render(this, value)) return;
            findViewById(R.id.story_empty).setVisibility(value.data.isEmpty() ? View.VISIBLE : View.GONE);
            adapter.submitList(value.data);
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!StoryUi.owns(this)) finish();
    }
}
