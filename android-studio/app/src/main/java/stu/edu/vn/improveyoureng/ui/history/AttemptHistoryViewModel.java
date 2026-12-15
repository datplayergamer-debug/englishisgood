package stu.edu.vn.improveyoureng.ui.history;

import java.util.List;
import java.util.function.BooleanSupplier;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary;
import stu.edu.vn.improveyoureng.data.repository.AttemptHistoryRepository;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

final class AttemptHistoryViewModel extends RemoteReadViewModel<List<AttemptSummary>> {
    AttemptHistoryViewModel(BooleanSupplier owns, AttemptHistoryRepository repository) {
        super(owns, repository::history);
    }
}
