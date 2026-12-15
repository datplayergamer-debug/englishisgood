package stu.edu.vn.improveyoureng.ui.notebook;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.List;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;
import stu.edu.vn.improveyoureng.data.repository.NotebookEntries;
import stu.edu.vn.improveyoureng.data.repository.NotebookEntries.Entry;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;
import stu.edu.vn.improveyoureng.ui.main.MainActivity;

public final class NotebookFragment extends Fragment {
    private SavedEntriesModel model;
    public NotebookFragment() { super(R.layout.fragment_notebook); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.notebook_heading), true);
        var app = (TopicApplication) requireActivity().getApplication();
        model = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                return type.cast(new SavedEntriesModel(app));
            }
        }).get(SavedEntriesModel.class);
        RecyclerView list = view.findViewById(R.id.notebook_list);
        NotebookAdapter adapter = new NotebookAdapter(entry -> {
            if (entry.official != null) startActivity(WordDetailActivity.intent(requireContext(), entry.official));
            else if (entry.ai != null) startActivity(AiWordDetailActivity.intent(requireContext(), entry.ai));
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext())); list.setAdapter(adapter);
        view.findViewById(R.id.retry_button).setOnClickListener(v -> refresh());
        view.findViewById(R.id.notebook_explore).setOnClickListener(v -> ((MainActivity) requireActivity()).showLearning());
        model.state.observe(getViewLifecycleOwner(), state -> {
            ListUiState<Entry> data = state.error != null ? ListUiState.error(state.error)
                    : state.data == null ? ListUiState.loading() : ListUiState.success(state.data);
            ListUiState.Status status = data.status;
            boolean loaded = state.data != null;
            view.findViewById(R.id.loading_state).setVisibility(status == ListUiState.Status.LOADING ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.empty_state).setVisibility(status == ListUiState.Status.EMPTY ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.error_state).setVisibility(status == ListUiState.Status.ERROR ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.notebook_states).setVisibility(status == ListUiState.Status.CONTENT ? View.GONE : View.VISIBLE);
            list.setVisibility(status == ListUiState.Status.CONTENT ? View.VISIBLE : View.GONE);
            TextView count = view.findViewById(R.id.notebook_count);
            count.setVisibility(loaded ? View.VISIBLE : View.GONE);
            count.setText(getString(R.string.notebook_count, data.items.size()));
            if (data.error != null) ((TextView) view.findViewById(R.id.error_message)).setText(data.error.message);
            if (loaded) adapter.submitList(data.items);
        });
    }
    @Override public void onResume() { super.onResume(); if (model != null) refresh(); }
    private void refresh() {
        if (model == null) return;
        var state = model.state.getValue();
        if (state == null || state.data != null || state.error != null) model.load();
    }

    public static final class SavedEntriesModel extends RemoteReadViewModel<List<Entry>> {
        SavedEntriesModel(TopicApplication app) {
            super(() -> true, callback -> NotebookEntries.load(app.getNotebookRepository(), app.getAiRepository(), callback));
        }
    }

    @Override public void onDestroyView() {
        ((RecyclerView) requireView().findViewById(R.id.notebook_list)).setAdapter(null);
        super.onDestroyView();
    }
}
