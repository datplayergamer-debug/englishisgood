package stu.edu.vn.improveyoureng.ui.history;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Consumer;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary;
import stu.edu.vn.improveyoureng.data.model.Story;

final class AttemptHistoryAdapter extends ListAdapter<AttemptSummary, AttemptHistoryAdapter.Row> {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy", VIETNAMESE)
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final Consumer<AttemptSummary> open;

    AttemptHistoryAdapter(Consumer<AttemptSummary> open) {
        super(new DiffUtil.ItemCallback<AttemptSummary>() {
            @Override public boolean areItemsTheSame(@NonNull AttemptSummary a, @NonNull AttemptSummary b) {
                return a.type == b.type && a.id.equals(b.id);
            }

            @Override public boolean areContentsTheSame(@NonNull AttemptSummary a, @NonNull AttemptSummary b) {
                return a.title.equals(b.title) && java.util.Objects.equals(a.mode, b.mode) && a.score.equals(b.score)
                        && a.correct == b.correct && a.total == b.total && a.submittedAt.equals(b.submittedAt);
            }
        });
        this.open = open;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull @Override public Row onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Row(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_quiz, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Row row, int position) {
        AttemptSummary item = getItem(position);
        Context context = row.itemView.getContext();
        String kind = item.mode == null ? context.getString(R.string.attempt_quiz)
                : context.getString(R.string.attempt_story, context.getString(
                        item.mode == Story.Mode.EASY ? R.string.story_easy : R.string.story_hard));
        row.title.setText(item.title);
        row.details.setText(context.getString(R.string.attempt_row, kind,
                String.format(VIETNAMESE, "%.2f", item.score), item.correct, item.total, DATE.format(item.submittedAt)));
        row.itemView.setOnClickListener(open == null ? null : view -> open.accept(item));
        row.itemView.setClickable(open != null);
        row.itemView.setFocusable(open != null);
    }

    static final class Row extends RecyclerView.ViewHolder {
        final TextView title, details;

        Row(View view) {
            super(view);
            title = view.findViewById(R.id.quiz_row_title);
            details = view.findViewById(R.id.quiz_row_detail);
        }
    }
}
