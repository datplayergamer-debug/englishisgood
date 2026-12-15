package stu.edu.vn.improveyoureng.data.repository;

import java.util.UUID;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizResult;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public interface QuizRepository {
    Request list(long topicId, TopicRepository.Callback<Quiz.Summary> callback);
    Request submit(long owner, QuizDraft draft, Callback<Void> callback);
    Request history(Callback<List<QuizResult.Summary>> callback);
    Request attempt(UUID attemptId, Callback<QuizResult> callback);
    Request detail(long topicId, long quizId, Callback<Quiz> callback);
}
