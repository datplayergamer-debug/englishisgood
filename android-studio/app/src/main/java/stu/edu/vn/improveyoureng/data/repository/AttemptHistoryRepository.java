package stu.edu.vn.improveyoureng.data.repository;

import java.util.List;
import java.util.UUID;
import stu.edu.vn.improveyoureng.data.model.AttemptDetail;
import stu.edu.vn.improveyoureng.data.model.AttemptSummary;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public interface AttemptHistoryRepository {
    Request history(Callback<List<AttemptSummary>> callback);
    Request detail(AttemptSummary.Type type, UUID id, Callback<AttemptDetail> callback);
}
