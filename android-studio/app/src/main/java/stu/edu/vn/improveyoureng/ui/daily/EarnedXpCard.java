package stu.edu.vn.improveyoureng.ui.daily;

import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class EarnedXpCard {
    static final int XP_PER_LEVEL = 100;

    private EarnedXpCard() {}

    public static void bind(View root, LifecycleOwner lifecycle, TopicApplication app) {
        View card = root.findViewById(R.id.earned_xp_card);
        TextView label = card.findViewById(R.id.earned_xp_label);
        ProgressBar progress = card.findViewById(R.id.earned_xp_progress);
        lifecycle.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            private Request request;
            private int generation;

            @Override public void onResume(LifecycleOwner source) {
                long owner = app.currentUserId();
                if (owner <= 0) return;
                int expected = ++generation;
                request = app.getDailyRepository().earnedXp(owner, new Callback<Long>() {
                    @Override public void onSuccess(Long xp) {
                        if (expected != generation || app.currentUserId() != owner) return;
                        label.setText(card.getContext().getString(R.string.daily_xp_card, xp / XP_PER_LEVEL + 1, xp));
                        progress.setProgress((int) (xp % XP_PER_LEVEL));
                        card.setVisibility(View.VISIBLE);
                    }

                    @Override public void onError(ApiError error) {
                        if (expected == generation) card.setVisibility(View.GONE);
                    }
                });
            }

            @Override public void onPause(LifecycleOwner source) {
                generation++;
                card.setVisibility(View.GONE);
                if (request != null) {
                    request.cancel();
                    request = null;
                }
            }
        });
    }
}
