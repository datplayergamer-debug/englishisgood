package stu.edu.vn.improveyoureng.ui.story;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.view.View;
import stu.edu.vn.improveyoureng.ui.notebook.NotebookViewModel;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import java.util.Collections;
import java.util.Map;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryReviewAdapter extends RecyclerView.Adapter<StoryReviewAdapter.Holder> {
    private List<Story.Review> items;

    private final NotebookViewModel notebook;
    private Map<Long, Vocabulary> words = Collections.emptyMap();

    public StoryReviewAdapter(List<Story.Review> items, NotebookViewModel notebook) {
        this.items = items;
        this.notebook = notebook;
    }

    public void replaceRows(List<Story.Review> next) {
        int previous = items.size();
        items = next;
        if (previous > 0) notifyItemRangeRemoved(0, previous);
        if (!items.isEmpty()) notifyItemRangeInserted(0, items.size());
    }

    void words(Map<Long, Vocabulary> words) {
        this.words = words;
        notifyItemRangeChanged(0, getItemCount());
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_story_review, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        var item = items.get(position);
        var context = holder.label.getContext();
        holder.label.setText(context.getString(R.string.story_review_item, position + 1,
                context.getString(item.isCorrect ? R.string.story_correct : R.string.story_incorrect),
                item.submitted == null ? context.getString(R.string.story_unanswered) : item.submitted, item.correct));
        if (notebook == null) {
            holder.save.setVisibility(View.GONE);
            return;
        }
        Vocabulary word = words.get(item.vocabularyId);
        var state = notebook.getState().getValue();
        boolean saved = notebook.isSaved(item.vocabularyId);
        holder.save.setVisibility(item.isCorrect || word == null ? View.GONE : View.VISIBLE);
        holder.save.setEnabled(!saved && state.loaded() && !state.saving);
        holder.save.setText(saved ? R.string.story_saved_word
                : state.saving && state.operationWord.id == item.vocabularyId ? R.string.notebook_saving
                : R.string.notebook_save);
        holder.save.setOnClickListener(view -> notebook.setSaved(word, true));
    }

    @Override public int getItemCount() {
        return items.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView label;
        final TextView save;
        Holder(View row) {
            super(row);
            label = row.findViewById(R.id.story_review_text);
            save = row.findViewById(R.id.story_save_word);
        }
    }
}
