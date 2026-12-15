package stu.edu.vn.englishbackend.history;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import stu.edu.vn.englishbackend.quiz.QuizAttemptService;
import stu.edu.vn.englishbackend.story.StoryAttemptService;

@RestController
@RequestMapping("/api/v1/me/attempts")
@SecurityRequirement(name = "bearerAuth")
public class AttemptHistoryController {
    private final QuizAttemptService quizzes;
    private final StoryAttemptService stories;

    public AttemptHistoryController(QuizAttemptService quizzes, StoryAttemptService stories) {
        this.quizzes = quizzes;
        this.stories = stories;
    }

    @GetMapping
    public List<?> history(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String type) {
        long owner = Long.parseLong(jwt.getSubject());
        return switch (type) {
            case "QUIZ" -> quizzes.history(owner);
            case "STORY" -> stories.history(owner);
            case "ALL" -> Stream.concat(
                    quizzes.history(owner).stream().map(row -> new AttemptSummary(row.type(),
                            row.attemptId(), row.quizTitle(), null, row.score(), row.correctCount(),
                            row.totalCount(), row.submittedAt())),
                    stories.history(owner).stream().map(row -> new AttemptSummary(row.type(),
                            row.attemptId(), row.storyTitle(), row.mode().name(), row.score(), row.correctCount(),
                            row.totalCount(), row.submittedAt())))
                    .sorted(Comparator
                            .comparing((AttemptSummary row) -> row.submittedAt())
                            .thenComparing((AttemptSummary row) -> row.attemptId())
                            .thenComparing((AttemptSummary row) -> row.type())
                            .reversed())
                    .toList();
            default -> throw invalidType();
        };
    }

    @GetMapping("/{attemptId}")
    public Object detail(@AuthenticationPrincipal Jwt jwt, @PathVariable String attemptId,
                         @RequestParam(defaultValue = "") String type) {
        long owner = Long.parseLong(jwt.getSubject());
        return switch (type) {
            case "QUIZ" -> quizzes.detail(owner, attemptId);
            case "STORY" -> stories.detail(owner, attemptId);
            default -> throw invalidType();
        };
    }

    public record AttemptSummary(String type, String attemptId, String title, String mode, BigDecimal score,
                                 int correctCount, int totalCount, Instant submittedAt) {}

    private static ResponseStatusException invalidType() {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Loại lượt làm không hợp lệ.");
    }
}
