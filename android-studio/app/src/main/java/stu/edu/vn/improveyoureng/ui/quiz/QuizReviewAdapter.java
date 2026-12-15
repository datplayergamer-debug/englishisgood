package stu.edu.vn.improveyoureng.ui.quiz;

import android.content.Context;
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
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizResult;

public final class QuizReviewAdapter extends RecyclerView.Adapter<QuizReviewAdapter.ReviewRow> {
    private List<QuizResult.ReviewItem> rows = Collections.emptyList();

    public void replaceRows(List<QuizResult.ReviewItem> next) {
        int previousSize = rows.size();
        rows = next;
        if (previousSize > 0) notifyItemRangeRemoved(0, previousSize);
        if (!rows.isEmpty()) notifyItemRangeInserted(0, rows.size());
    }

    @NonNull @Override public ReviewRow onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new ReviewRow(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_quiz_review, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull ReviewRow row, int position) {
        Context context = row.itemView.getContext();
        QuizResult.ReviewItem item = rows.get(position);
        String outcome = context.getString(item.selectedKey == null ? R.string.quiz_review_blank
                : item.correct ? R.string.quiz_review_correct : R.string.quiz_review_wrong);
        row.status.setText(context.getString(R.string.quiz_review_status, position + 1, outcome));
        row.prompt.setText(item.question.prompt);
        StringBuilder options = new StringBuilder();
        for (int i = 0; i < Quiz.KEYS.length(); i++) {
            if (i > 0) options.append('\n');
            options.append(option(context, item.question, i));
        }
        row.options.setText(options);
        row.selected.setText(context.getString(R.string.quiz_review_selected, item.selectedKey == null
                ? context.getString(R.string.quiz_review_blank)
                : option(context, item.question, item.question.optionOrder.indexOf(item.selectedKey))));
        row.answer.setText(context.getString(R.string.quiz_review_answer,
                option(context, item.question, item.question.optionOrder.indexOf(item.correctKey))));
        boolean explain = item.explanation != null && !item.explanation.trim().isEmpty();
        row.explanation.setVisibility(explain ? View.VISIBLE : View.GONE);
        if (explain) row.explanation.setText(context.getString(R.string.quiz_review_explanation, item.explanation));
    }

    @Override public int getItemCount() {
        return rows.size();
    }
    static final class ReviewRow extends RecyclerView.ViewHolder {
        final TextView status, prompt, options, selected, answer, explanation;

        ReviewRow(View view) {
            super(view);
            status = view.findViewById(R.id.quiz_review_status);
            prompt = view.findViewById(R.id.quiz_review_prompt);
            options = view.findViewById(R.id.quiz_review_options);
            selected = view.findViewById(R.id.quiz_review_selected);
            answer = view.findViewById(R.id.quiz_review_answer);
            explanation = view.findViewById(R.id.quiz_review_explanation);
            ViewCompat.setAccessibilityHeading(status, true);
        }
    }

    private static String option(Context context, Quiz.Question question, int position) {
        return context.getString(R.string.quiz_option, String.valueOf(Quiz.KEYS.charAt(position)),
                question.optionTextAt(position));
    }
}
