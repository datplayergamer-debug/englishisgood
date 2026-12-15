package stu.edu.vn.improveyoureng.data.repository;

import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;

public interface TopicRepository {
    // Trả đúng một kết quả bất đồng bộ trên main thread, trừ khi đã hủy.
    interface Callback<T> {
        void onSuccess(List<T> items);
        void onError(ApiError error);
    }

    interface Request {
        void cancel();
    }

    Request getTopics(Callback<Topic> callback);
    Request getVocabulary(long topicId, Callback<Vocabulary> callback);
}
