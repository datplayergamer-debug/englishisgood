package stu.edu.vn.englishbackend.story;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class StoryDtos {
    private StoryDtos() {}

    public enum Mode {
        EASY, HARD;

        static Mode parse(String value) {
            try {
                return valueOf(value);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Chế độ làm bài không hợp lệ.");
            }
        }
    }

    public record Summary(long id, long topicId, String title, int keywordCount) {}
    public record Story(long id, long topicId, String title, String content, String translationVi, int keywordCount, List<Keyword> keywords) {}
    public record Keyword(long blankId, long vocabularyId, int start, int end) {}
    public record StoryBlank(long blankId, int position) {}
    public record StoryTest(long storyId, Mode mode, String contentWithBlanks, List<StoryBlank> blanks,
                            @JsonInclude(JsonInclude.Include.NON_NULL) List<String> wordBank) {}
    public record StoryResult(String attemptId, long storyId, Mode mode, BigDecimal score,
                              int correctCount, int totalCount, List<ReviewItem> review) {}
    public record ReviewItem(long blankId, String submittedText, String correctText, boolean isCorrect,
                             long vocabularyId) {}
}
