package stu.edu.vn.improveyoureng.ui.story;

import android.view.LayoutInflater;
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
import stu.edu.vn.improveyoureng.data.model.Story;

final class StoryHistoryAdapter extends ListAdapter<Story.HistoryItem, StoryHistoryAdapter.Holder> {
    private static final Locale VI = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy", VI)
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private final Consumer<Story.HistoryItem> select;

    StoryHistoryAdapter(Consumer<Story.HistoryItem> select) {
        super(new DiffUtil.ItemCallback<Story.HistoryItem>() {
            @Override public boolean areItemsTheSame(@NonNull Story.HistoryItem a, @NonNull Story.HistoryItem b) {
                return a.attemptId.equals(b.attemptId);
            }

            @Override public boolean areContentsTheSame(@NonNull Story.HistoryItem a, @NonNull Story.HistoryItem b) {
                return a.title.equals(b.title) && a.mode.equals(b.mode) && a.score.equals(b.score)
                        && a.submittedAt.equals(b.submittedAt);
            }
        });
        this.select = select;
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder((TextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.item_story, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        var item = getItem(position);
        var context = holder.label.getContext();
        holder.label.setText(context.getString(R.string.story_history_item, item.title,
                context.getString(item.mode == Story.Mode.EASY ? R.string.story_easy : R.string.story_hard),
                String.format(VI, "%.2f", item.score), DATE.format(item.submittedAt)));
        holder.label.setOnClickListener(view -> select.accept(item));
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView label;

        Holder(TextView label) {
            super(label);
            this.label = label;
        }
    }
}
