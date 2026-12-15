package stu.edu.vn.improveyoureng.ui.daily;

import java.util.List;
import java.util.UUID;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public interface DailyRepository extends StudyTimeTracker.Sink {
    Request today(long owner, Callback<DailyPlan> callback);
    Request upgrade(long owner, long planId, DailyPlan.Difficulty difficulty, Callback<DailyPlan> callback);
    Request points(long owner, Callback<List<DailyPlan.Point>> callback);
    default Request points(long owner, long beforeId, Callback<List<DailyPlan.Point>> callback) {
        return points(owner, callback);
    }
    default Request startFlashcards(long owner, UUID id, long topic, Callback<List<Long>> callback) {
        throw new UnsupportedOperationException();
    }
    default Request finishFlashcards(long owner, UUID id, List<Long> cards, Callback<Void> callback) {
        throw new UnsupportedOperationException();
    }
    Request earnedXp(long owner, Callback<Long> callback);
}
