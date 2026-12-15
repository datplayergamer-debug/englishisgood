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
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Topic;

public final class TopicAdapter extends RecyclerView.Adapter<TopicAdapter.Holder> {
    public interface OnTopicClick { void onClick(Topic topic); }
    private final OnTopicClick listener;
    private List<Topic> items = Collections.emptyList();

    public TopicAdapter(OnTopicClick listener) {
        this.listener = listener;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    public void submitList(List<Topic> items) {
        if (this.items == items) return;
        this.items = items;
        notifyDataSetChanged();
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_topic, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Topic topic = items.get(position);
        holder.name.setText(topic.name);
        holder.count.setText(holder.itemView.getContext().getString(R.string.word_count, topic.wordCount));
        holder.itemView.setOnClickListener(v -> listener.onClick(topic));
    }

    @Override public int getItemCount() { return items.size(); }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView name, count;
        Holder(View view) {
            super(view);
            ViewCompat.setScreenReaderFocusable(view, true);
            name = view.findViewById(R.id.topic_name);
            count = view.findViewById(R.id.topic_count);
        }
    }
}
