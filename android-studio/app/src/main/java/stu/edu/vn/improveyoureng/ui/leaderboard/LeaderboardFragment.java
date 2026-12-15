package stu.edu.vn.improveyoureng.ui.leaderboard;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.WeeklyLeaderboard;

public final class LeaderboardFragment extends Fragment {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", VIETNAMESE);
    private LeaderboardViewModel model;

    public LeaderboardFragment() {
        super(R.layout.fragment_leaderboard);
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.leaderboard_title), true);
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.leaderboard_mine), true);
        model = new ViewModelProvider(this).get(LeaderboardViewModel.class);
        model.state.observe(getViewLifecycleOwner(), state -> render(view, state));
        view.findViewById(R.id.retry_button).setOnClickListener(v -> load());
        View.OnClickListener rules = v -> startActivity(new Intent(requireContext(), LeaderboardRulesActivity.class));
        view.findViewById(R.id.leaderboard_rules).setOnClickListener(rules);
        view.findViewById(R.id.leaderboard_rules_icon).setOnClickListener(rules);
    }

    @Override public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        var app = (TopicApplication) requireActivity().getApplication();
        model.load(app.getLeaderboardRepository(), app.currentUserId());
    }

    private void render(View root, LeaderboardViewModel.State state) {
        var board = state.board;
        root.findViewById(R.id.leaderboard_loading)
                .setVisibility(board == null && state.error == null ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.leaderboard_error).setVisibility(state.error == null ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.leaderboard_content).setVisibility(board == null ? View.GONE : View.VISIBLE);
        if (state.error != null) text(root, R.id.error_message).setText(state.error.message);
        if (board == null) return;

        text(root, R.id.leaderboard_dates).setText(getString(R.string.leaderboard_dates,
                DATE.format(board.start), DATE.format(board.endExclusive.minusDays(1))));
        text(root, R.id.leaderboard_my_rank).setText(board.myRank == null ? getString(R.string.leaderboard_unranked)
                : getString(R.string.leaderboard_rank, board.myRank));
        text(root, R.id.leaderboard_my_points).setText(getString(R.string.leaderboard_points, number(board.myPoints)));
        root.findViewById(R.id.leaderboard_empty).setVisibility(board.entries.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.leaderboard_podium).setVisibility(board.entries.isEmpty() ? View.GONE : View.VISIBLE);
        int[] podium = { R.id.leaderboard_podium_first, R.id.leaderboard_podium_second, R.id.leaderboard_podium_third };
        for (int i = 0; i < podium.length; i++) {
            View slot = root.findViewById(podium[i]);
            boolean available = i < board.entries.size();
            slot.setVisibility(available ? View.VISIBLE : View.GONE);
            if (available) bind(slot, board.entries.get(i));
        }
        LinearLayout rows = root.findViewById(R.id.leaderboard_rows);
        rows.removeAllViews();
        for (WeeklyLeaderboard.Entry entry : board.entries) {
            View row = getLayoutInflater().inflate(R.layout.item_leaderboard_row, rows, false);
            TextView place = text(row, R.id.leaderboard_place);
            place.setText(number(entry.rank));
            place.setContentDescription(getString(R.string.leaderboard_rank, entry.rank));
            bind(row, entry);
            rows.addView(row);
        }
    }

    private void bind(View row, WeeklyLeaderboard.Entry entry) {
        text(row, R.id.leaderboard_initials).setText(initials(entry.name));
        text(row, R.id.leaderboard_name).setText(entry.name);
        TextView score = text(row, R.id.leaderboard_score);
        String points = number(entry.points);
        score.setText(points);
        score.setContentDescription(getString(R.string.leaderboard_points, points));
    }

    private static String initials(String name) {
        String[] words = name.trim().split("\\s+");
        String first = new String(Character.toChars(words[0].codePointAt(0)));
        if (words.length == 1) return first.toUpperCase(VIETNAMESE);
        String last = new String(Character.toChars(words[words.length - 1].codePointAt(0)));
        return (first + last).toUpperCase(VIETNAMESE);
    }

    private static String number(long value) {
        return NumberFormat.getIntegerInstance(VIETNAMESE).format(value);
    }

    private static TextView text(View root, int id) {
        return root.findViewById(id);
    }
}
