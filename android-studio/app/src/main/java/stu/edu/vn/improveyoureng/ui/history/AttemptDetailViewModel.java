package stu.edu.vn.improveyoureng.ui.history;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import stu.edu.vn.improveyoureng.data.model.AttemptDetail;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary.Type;
import stu.edu.vn.improveyoureng.data.repository.AttemptHistoryRepository;
import stu.edu.vn.improveyoureng.ui.common.RemoteReadViewModel;

final class AttemptDetailViewModel extends RemoteReadViewModel<AttemptDetail> {
    AttemptDetailViewModel(BooleanSupplier owns, AttemptHistoryRepository repository, Type type, UUID id) {
        super(owns, callback -> repository.detail(type, id, callback));
    }
}
