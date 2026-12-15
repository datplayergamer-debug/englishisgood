package stu.edu.vn.improveyoureng.ui.quiz;

import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Collections;
import java.util.List;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.QuizResult;

public final class QuizHistoryActivity extends AppCompatActivity {
    public static Intent intent(Context context, long owner) {
        return new Intent(context, QuizHistoryActivity.class).putExtra(QuizUi.OWNER, owner);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!QuizUi.hasOwner(this)) {
            finish();
            return;
        }
        setContentView(R.layout.activity_quiz_history);
        QuizUi.prepare(this);
        TopicApplication app = (TopicApplication) getApplication();
        RemoteReadViewModel<List<QuizResult.Summary>> model = QuizUi.readModel(this, app.getQuizRepository()::history);
        RecyclerView list = findViewById(R.id.quiz_history_list);
        HistoryAdapter adapter = new HistoryAdapter();
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter.setStateRestorationPolicy(RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        list.setAdapter(adapter);
        findViewById(R.id.retry_button).setOnClickListener(view -> model.load());
        model.state.observe(this, state -> {
            boolean ready = QuizUi.renderRead(this, state);
            adapter.replaceRows(ready ? state.data : Collections.emptyList());
            findViewById(R.id.quiz_history_empty).setVisibility(ready && adapter.rows.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!QuizUi.hasOwner(this)) finish();
    }

    private final class HistoryAdapter extends RecyclerView.Adapter<HistoryRow> {
        private List<QuizResult.Summary> rows = Collections.emptyList();

        void replaceRows(List<QuizResult.Summary> next) {
            int previousSize = rows.size();
            rows = next;
            if (previousSize > 0) notifyItemRangeRemoved(0, previousSize);
            if (!rows.isEmpty()) notifyItemRangeInserted(0, rows.size());
        }

        @NonNull @Override public HistoryRow onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new HistoryRow(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_quiz, parent, false));
        }

        @Override public void onBindViewHolder(@NonNull HistoryRow row, int position) {
            QuizResult.Summary result = rows.get(position);
            row.title.setText(result.title);
            row.details.setText(getString(R.string.quiz_history_row, QuizUi.score(result), QuizUi.submittedAt(result)));
            row.itemView.setOnClickListener(view -> {
                if (!QuizUi.hasOwner(QuizHistoryActivity.this)) return;
                startActivity(QuizResultActivity.intent(QuizHistoryActivity.this,
                        getIntent().getLongExtra(QuizUi.OWNER, -1), result.attemptId));
            });
        }

        @Override public int getItemCount() {
            return rows.size();
        }
    }

    private static final class HistoryRow extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView details;

        HistoryRow(View view) {
            super(view);
            title = view.findViewById(R.id.quiz_row_title);
            details = view.findViewById(R.id.quiz_row_detail);
        }
    }
}
