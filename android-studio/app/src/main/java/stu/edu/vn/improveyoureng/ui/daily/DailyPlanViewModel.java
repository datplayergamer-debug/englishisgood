package stu.edu.vn.improveyoureng.ui.daily;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.util.function.BooleanSupplier;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

final class DailyPlanViewModel extends ViewModel {
    final MutableLiveData<DailyPlan> plan = new MutableLiveData<>();
    final MutableLiveData<ApiError> error = new MutableLiveData<>();
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final DailyRepository repository;
    private final long owner;
    private final BooleanSupplier current;
    private Request request;

    DailyPlanViewModel(DailyRepository repository, long owner, BooleanSupplier current) {
        this.repository = repository;
        this.owner = owner;
        this.current = current;
    }

    void load() {
        if (!current.getAsBoolean() || Boolean.TRUE.equals(busy.getValue())) return;
        request = repository.today(owner, begin());
    }

    void upgrade(DailyPlan.Difficulty level) {
        var shown = plan.getValue();
        if (!current.getAsBoolean() || shown == null || level.ordinal() <= shown.difficulty.ordinal()
                || Boolean.TRUE.equals(busy.getValue())) return;
        request = repository.upgrade(owner, shown.id, level, begin());
    }

    private Callback<DailyPlan> begin() {
        error.setValue(null);
        busy.setValue(true);
        return new Callback<DailyPlan>() {
            @Override public void onSuccess(DailyPlan value) {
                if (!current.getAsBoolean()) return;
                plan.setValue(value);
                busy.setValue(false);
            }

            @Override public void onError(ApiError failure) {
                if (!current.getAsBoolean()) return;
                error.setValue(failure);
                busy.setValue(false);
            }
        };
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }
}
