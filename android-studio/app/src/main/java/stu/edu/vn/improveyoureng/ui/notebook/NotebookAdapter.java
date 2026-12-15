package stu.edu.vn.improveyoureng.ui.notebook;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import java.util.function.Consumer;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.repository.NotebookEntries.Entry;

public final class NotebookAdapter extends ListAdapter<Entry, NotebookAdapter.Holder> {
    private final Consumer<Entry> open;
    public NotebookAdapter(Consumer<Entry> open) {
        super(new DiffUtil.ItemCallback<Entry>() {
            @Override public boolean areItemsTheSame(@NonNull Entry a, @NonNull Entry b) {
                if (a.official != null && b.official != null) return a.official.id == b.official.id;
                return a.ai != null && b.ai != null && AiWord.key(a.word).equals(AiWord.key(b.word));
            }

            @Override public boolean areContentsTheSame(@NonNull Entry a, @NonNull Entry b) {
                return a.word.equals(b.word) && a.meaning.equals(b.meaning) && phonetic(a).equals(phonetic(b));
            }
        });
        this.open = open;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_notebook, parent, false));
    }
    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Entry word = getItem(position);
        holder.word.setText(word.word);
        if (word.ai != null) holder.phonetic.setText(R.string.ai_source_label);
        else holder.phonetic.setText(phonetic(word));
        holder.meaning.setText(word.meaning);
        holder.itemView.setOnClickListener(v -> {
            int item = holder.getBindingAdapterPosition();
            if (item != RecyclerView.NO_POSITION) open.accept(getItem(item));
        });
    }
    private static String phonetic(Entry entry) {
        return entry.official == null ? "" : entry.official.phonetic;
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView word, phonetic, meaning;
        Holder(View root) {
            super(root); ViewCompat.setScreenReaderFocusable(root, true);
            word = root.findViewById(R.id.word); phonetic = root.findViewById(R.id.phonetic); meaning = root.findViewById(R.id.meaning);
        }
    }
}
