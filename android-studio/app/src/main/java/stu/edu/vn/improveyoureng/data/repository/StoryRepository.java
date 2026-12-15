package stu.edu.vn.improveyoureng.data.repository;

import java.util.List;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public interface StoryRepository {
    Request history(Callback<List<Story.HistoryItem>> callback);
    Request attempt(Story.HistoryItem item, Callback<Story.Result> callback);
    Request submit(long owner, JSONObject payload, Callback<Story.Result> callback);
    Request list(long topicId, Callback<List<Story.Summary>> callback);
    Request readRandom(long topicId, Callback<Story.Reading> callback);
    Request read(long topicId, long id, Callback<Story.Reading> callback);
    Request exercise(long id, Story.Mode mode, Callback<Story.Exercise> callback);
}
