package stu.edu.vn.improveyoureng.ui.notebook;

import android.view.View;
import android.widget.TextView;
import androidx.lifecycle.LifecycleOwner;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

public final class NotebookSaveControls {
    private final View root;
    private final NotebookViewModel model;
    private Vocabulary word;
    public NotebookSaveControls(View root, LifecycleOwner owner, NotebookViewModel model) {
        this.root = root; this.model = model;
        root.findViewById(R.id.notebook_save).setOnClickListener(v -> {
            if (word != null) model.setSaved(word, !model.isSaved(word.id));
        });
        root.findViewById(R.id.notebook_retry).setOnClickListener(v -> model.refresh());
        model.getState().observe(owner, state -> render());
    }
    public void setWord(Vocabulary word) { this.word = word; render(); }
    private void render() {
        NotebookViewModel.State state = model.getState().getValue();
        TextView button = root.findViewById(R.id.notebook_save);
        button.setEnabled(word != null && state.loaded() && !state.saving);
        int text = state.saving ? R.string.notebook_saving : state.data.status == ListUiState.Status.LOADING ? R.string.notebook_checking
                : word != null && model.isSaved(word.id) ? R.string.notebook_remove : R.string.notebook_save;
        button.setText(text);
        TextView message = root.findViewById(R.id.notebook_message);
        String error = state.writeError == null ? null : root.getContext().getString(R.string.notebook_write_error,
                state.operationWord.word, state.writeError.message);
        if (state.data.error != null) error = state.data.error.message;
        message.setText(error);
        message.setVisibility(error == null ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.notebook_retry).setVisibility(state.data.status == ListUiState.Status.ERROR ? View.VISIBLE : View.GONE);
    }
}
