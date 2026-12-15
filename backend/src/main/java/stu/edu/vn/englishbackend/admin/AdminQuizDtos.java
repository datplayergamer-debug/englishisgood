package stu.edu.vn.englishbackend.admin;

import java.util.List;
import java.util.Set;
import stu.edu.vn.englishbackend.admin.AdminDtos.Status;

import static stu.edu.vn.englishbackend.admin.AdminDtos.*;

public final class AdminQuizDtos {
    private AdminQuizDtos() {}

    private static final Set<String> KEYS = Set.of("A", "B", "C", "D");

    public record QuizSummary(long id, long topicId, String title, Status status, Long replacesQuizId,
                              boolean everPublished, boolean superseded, int questionCount) {}
    public record QuizDetail(QuizSummary quiz, List<Question> questions) {}

    public record QuizInput(Long topicId, String title, List<Question> questions) {
        public QuizInput {
            title = required(title, 200, "Tiêu đề Quiz");
            if (questions == null || questions.stream().anyMatch(question -> question == null)) {
                throw invalid("Danh sách câu hỏi không hợp lệ.");
            }
            questions = List.copyOf(questions);
        }
    }

    public record Question(String prompt, String optionA, String optionB, String optionC, String optionD,
                           String correctKey, String explanation) {
        public Question {
            prompt = text(prompt, true, "Nội dung câu hỏi");
            optionA = required(optionA, 500, "Phương án A");
            optionB = required(optionB, 500, "Phương án B");
            optionC = required(optionC, 500, "Phương án C");
            optionD = required(optionD, 500, "Phương án D");
            if (correctKey == null || !KEYS.contains(correctKey)) {
                throw invalid("Hãy chọn đáp án đúng là A, B, C hoặc D.");
            }
            explanation = text(explanation, false, "Giải thích");
        }
    }
}
