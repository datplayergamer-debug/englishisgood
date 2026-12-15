package stu.edu.vn.improveyoureng.ui.daily;

import android.os.Bundle;
import android.widget.LinearLayout;
import androidx.appcompat.app.AppCompatActivity;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.BooleanSupplier;
import stu.edu.vn.improveyoureng.R;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class PointHistoryActivity extends AppCompatActivity {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public static android.content.Intent intent(android.content.Context context, long owner) {
        return DailyUi.intent(context, PointHistoryActivity.class, owner);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!DailyUi.prepare(this, R.string.daily_history_heading)) return;
        var app = DailyUi.app(this);
        long owner = DailyUi.owner(this);
        var model = DailyUi.model(this, PointsViewModel.class, () -> new PointsViewModel(app.getDailyRepository(),
                owner, () -> app.currentUserId() == owner));
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        model.rows.observe(this, rows -> render(model));
        model.error.observe(this, error -> render(model));
        model.busy.observe(this, busy -> render(model));
    }

    private void render(PointsViewModel model) {
        var rows = model.rows.getValue();
        if (!DailyUi.render(this, rows, model.error.getValue())) return;
        LinearLayout pane = findViewById(R.id.daily_content);
        pane.removeAllViews();
        if (rows.isEmpty()) {
            getLayoutInflater().inflate(R.layout.daily_point_empty, pane, true);
            pane.findViewById(R.id.history_open_plan).setOnClickListener(view -> {
                if (!DailyUi.owns(this)) return;
                var plan = DailyPlanActivity.intent(this, DailyUi.owner(this))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(plan);
            });
        }
        for (var point : rows) {
            DailyUi.text(pane, getString(R.string.daily_points_row, getString(reason(point.reason)),
                    point.delta, FORMAT.format(point.createdAt)), R.style.Text_Heading);
        }
        if (model.more) {
            var button = new com.google.android.material.button.MaterialButton(this);
            button.setText(R.string.daily_more_points);
            button.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
            button.setOnClickListener(view -> model.load());
            pane.addView(button);
        }
    }

    private static int reason(String code) {
        switch (code) {
            case "TASK_COMPLETED": return R.string.daily_points_task;
            case "PLAN_COMPLETED": return R.string.daily_points_plan;
            case "EXTRA_STUDY": return R.string.daily_points_extra;
            case "ITEM_PURCHASE": return R.string.item_history_purchase;
            default: return R.string.daily_points_other;
        }
    }

    static final class PointsViewModel extends ViewModel {
        final MutableLiveData<List<DailyPlan.Point>> rows = new MutableLiveData<>();
        final MutableLiveData<ApiError> error = new MutableLiveData<>();
        final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
        private final DailyRepository repository;
        private final long owner;
        private final BooleanSupplier current;
        private Request request;
        private long before;
        boolean more = true;

        PointsViewModel(DailyRepository repository, long owner, BooleanSupplier current) {
            this.repository = repository;
            this.owner = owner;
            this.current = current;
            load();
        }

        void load() {
            if (!current.getAsBoolean() || !more || Boolean.TRUE.equals(busy.getValue())) return;
            busy.setValue(true);
            error.setValue(null);
            request = repository.points(owner, before, new Callback<List<DailyPlan.Point>>() {
                @Override public void onSuccess(List<DailyPlan.Point> page) {
                    if (!current.getAsBoolean()) return;
                    var previous = rows.getValue();
                    var combined = previous == null ? new java.util.ArrayList<DailyPlan.Point>() : new java.util.ArrayList<>(previous);
                    long cursor = before;
                    for (var point : page) {
                        if (cursor > 0 && point.id >= cursor) {
                            onError(new ApiError("INVALID_RESPONSE", "Không đọc được trang giao dịch."));
                            return;
                        }
                        combined.add(point);
                        cursor = point.id;
                    }
                    before = cursor;
                    more = page.size() == 50;
                    rows.setValue(combined);
                    busy.setValue(false);
                }
                @Override public void onError(ApiError failure) {
                    if (!current.getAsBoolean()) return;
                    error.setValue(failure);
                    busy.setValue(false);
                }
            });
        }

        @Override protected void onCleared() {
            if (request != null) request.cancel();
        }
    }
}
