package stu.edu.vn.englishbackend.admin;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static stu.edu.vn.englishbackend.admin.AdminDtos.invalid;
import static stu.edu.vn.englishbackend.admin.AdminQuizDtos.*;

@Service
public class AdminQuizService {
    private final AdminContentRepository content;
    private final AdminQuizRepository quizzes;

    public AdminQuizService(AdminContentRepository content, AdminQuizRepository quizzes) {
        this.content = content;
        this.quizzes = quizzes;
    }

    public List<QuizSummary> list(Long topicId) {
        return quizzes.list(topicId);
    }

    @Transactional(readOnly = true)
    public QuizDetail detail(long id) {
        return new QuizDetail(quizzes.quiz(id), quizzes.questions(id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuizDetail create(QuizInput input) {
        if (input.topicId() == null || input.topicId() <= 0) throw invalid("Hãy chọn chủ đề hợp lệ.");
        content.lockTopic(input.topicId());
        long id = quizzes.insert(input.topicId(), input.title(), null);
        quizzes.insertQuestions(id, input.questions());
        return detail(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuizDetail save(long id, QuizInput input) {
        saveDraft(lockTopicAndReadQuiz(id), input);
        return detail(id);
    }

    private void saveDraft(QuizSummary quiz, QuizInput input) {
        if (quiz.everPublished()) throw conflict("Hãy mở bản nháp để sửa đề đã xuất bản.");
        if (input.topicId() != null && input.topicId() != quiz.topicId()) {
            throw invalid("Quiz phải giữ nguyên chủ đề hiện tại.");
        }
        quizzes.save(quiz.id(), input);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long id) {
        if (lockTopicAndReadQuiz(id).everPublished()) {
            quizzes.deletePublished(id);
        } else {
            quizzes.deleteDraft(id);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuizDetail draft(long id) {
        var quiz = lockTopicAndReadQuiz(id);
        if (!quiz.everPublished()) throw conflict("Quiz này chưa từng xuất bản.");
        requireCurrent(quiz);
        Long existing = quizzes.successor(id);
        if (existing != null) return detail(existing);
        long draftId = quizzes.insert(quiz.topicId(), quiz.title(), id);
        quizzes.copyQuestions(id, draftId);
        return detail(draftId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuizSummary publish(long id, QuizInput input) {
        var quiz = lockTopicAndReadQuiz(id);
        requireCurrent(quiz);
        int questionCount = input == null ? quiz.questionCount() : input.questions().size();
        if (questionCount == 0) throw conflict("Hãy thêm ít nhất một câu hỏi trước khi xuất bản.");
        if (input != null) saveDraft(quiz, input);
        if (quiz.replacesQuizId() != null) quizzes.hide(quiz.replacesQuizId());
        quizzes.publish(id);
        return quizzes.quiz(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuizSummary hide(long id) {
        lockTopicAndReadQuiz(id);
        quizzes.hide(id);
        return quizzes.quiz(id);
    }

    private QuizSummary lockTopicAndReadQuiz(long id) {
        // One topic lock serializes edits and publication across both versions.
        content.lockTopic(quizzes.quiz(id).topicId());
        return quizzes.quiz(id);
    }

    private static void requireCurrent(QuizSummary quiz) {
        if (quiz.superseded()) throw conflict("Quiz này đã được thay bằng phiên bản mới.");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
