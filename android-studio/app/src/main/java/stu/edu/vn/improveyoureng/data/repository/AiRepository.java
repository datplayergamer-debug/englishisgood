package stu.edu.vn.improveyoureng.data.repository;

import java.util.List;
import stu.edu.vn.improveyoureng.data.model.AIWordResult;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.model.SentenceFeedback;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public interface AiRepository {
    Request lookup(String word, Callback<AIWordResult> callback);
    Request feedback(String sentence, Callback<SentenceFeedback> callback);
    Request savedWords(Callback<List<AiWord>> callback);
    Request save(AIWordResult result, Callback<Void> callback);
    Request remove(AiWord word, Callback<Void> callback);
}
