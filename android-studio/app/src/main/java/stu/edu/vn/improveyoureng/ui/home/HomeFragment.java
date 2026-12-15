package stu.edu.vn.improveyoureng.ui.home;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.daily.EarnedXpCard;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.daily.DailyPlanActivity;

public final class HomeFragment extends Fragment {
    public HomeFragment() { super(R.layout.fragment_home); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.home_title), true);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.topics_heading), true);
        TopicApplication application = (TopicApplication) requireActivity().getApplication();
        EarnedXpCard.bind(view, getViewLifecycleOwner(), application);
        View daily = view.findViewById(R.id.home_daily);
        daily.setVisibility(application.currentUserId() > 0 ? View.VISIBLE : View.GONE);
        daily.setOnClickListener(v -> {
            long owner = application.currentUserId();
            if (owner > 0) startActivity(DailyPlanActivity.intent(requireContext(), owner));
        });
        HomeViewModel viewModel = new ViewModelProvider(this,
                HomeViewModel.factory(application.getTopicRepository())).get(HomeViewModel.class);
        RecyclerView list = view.findViewById(R.id.topic_list);
        TopicAdapter adapter = new TopicAdapter(topic -> startActivity(
                TopicDetailActivity.intent(requireContext(), topic)));
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        view.findViewById(R.id.retry_button).setOnClickListener(v -> viewModel.load());
        viewModel.getState().observe(getViewLifecycleOwner(), state -> {
            view.findViewById(R.id.loading_state).setVisibility(state.status == ListUiState.Status.LOADING ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.empty_state).setVisibility(state.status == ListUiState.Status.EMPTY ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.error_state).setVisibility(state.status == ListUiState.Status.ERROR ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.state_scroll).setVisibility(state.status == ListUiState.Status.CONTENT ? View.GONE : View.VISIBLE);
            list.setVisibility(state.status == ListUiState.Status.CONTENT ? View.VISIBLE : View.GONE);
            if (state.error != null) ((TextView) view.findViewById(R.id.error_message)).setText(state.error.message);
            adapter.submitList(state.items);
        });
    }

    @Override public void onDestroyView() {
        ((RecyclerView) requireView().findViewById(R.id.topic_list)).setAdapter(null);
        super.onDestroyView();
    }
}
