package stu.edu.vn.improveyoureng.ui.home;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;

public final class VocabularyAdapter extends RecyclerView.Adapter<VocabularyAdapter.Holder> {
    private List<Vocabulary> items = Collections.emptyList();

    private final Consumer<Vocabulary> open;
    public VocabularyAdapter(Consumer<Vocabulary> open) {
        this.open = open;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    public void submitList(List<Vocabulary> items) {
        if (this.items == items) return;
        this.items = items;
        notifyDataSetChanged();
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vocabulary, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Vocabulary word = items.get(position);
        holder.itemView.setOnClickListener(v -> open.accept(word));
        holder.word.setText(word.word);
        holder.phonetic.setText(word.phonetic);
        holder.meaning.setText(word.meaningVi);
        holder.exampleEn.setText(word.exampleEn);
        holder.exampleVi.setText(word.exampleVi);
        holder.exampleVi.setVisibility(word.exampleVi == null ? View.GONE : View.VISIBLE);
    }

    @Override public int getItemCount() { return items.size(); }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView word, phonetic, meaning, exampleEn, exampleVi;
        Holder(View view) {
            super(view);
            ViewCompat.setScreenReaderFocusable(view, true);
            word = view.findViewById(R.id.word);
            phonetic = view.findViewById(R.id.phonetic);
            meaning = view.findViewById(R.id.meaning);
            exampleEn = view.findViewById(R.id.example_en);
            exampleVi = view.findViewById(R.id.example_vi);
        }
    }
}
