package stu.edu.vn.englishbackend.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import stu.edu.vn.englishbackend.ai.QuizGenerationService;
import tools.jackson.databind.JsonNode;

import static stu.edu.vn.englishbackend.admin.AdminQuizDtos.*;

@RestController
@RequestMapping("/api/v1/admin/quizzes")
@SecurityRequirement(name = "bearerAuth")
public class AdminQuizController {
    private final AdminQuizService quizzes;
    private final QuizGenerationService generation;

    public AdminQuizController(AdminQuizService quizzes, QuizGenerationService generation) {
        this.quizzes = quizzes;
        this.generation = generation;
    }

    @GetMapping
    public List<QuizSummary> list(@RequestParam(required = false) @Positive Long topicId) {
        return quizzes.list(topicId);
    }

    @GetMapping("/{id}")
    public QuizDetail detail(@PathVariable @Positive long id) {
        return quizzes.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public QuizDetail create(@RequestBody QuizInput input) {
        return quizzes.create(input);
    }

    public record GenerateQuiz(@NotNull @Positive Long topicId,
                               @Schema(type = "integer", minimum = "4", maximum = "20", example = "6")
                               JsonNode questionCount) {}

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public QuizDetail generate(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GenerateQuiz input) {
        var count = input.questionCount();
        Integer requested = null;
        if (count != null && !count.isNull()) {
            if (!count.isIntegralNumber() || !count.canConvertToInt()) {
                throw AdminDtos.invalid("Số lượng câu hỏi phải là số nguyên từ 4 đến 20.");
            }
            requested = count.asInt();
        }
        return quizzes.create(generation.buildDraft(Long.parseLong(jwt.getSubject()), input.topicId(), requested));
    }

    @PutMapping("/{id}")
    public QuizDetail save(@PathVariable @Positive long id, @RequestBody QuizInput input) {
        return quizzes.save(id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable @Positive long id) {
        quizzes.delete(id);
    }

    @PostMapping("/{id}/draft")
    public QuizDetail draft(@PathVariable @Positive long id) {
        return quizzes.draft(id);
    }

    @PostMapping("/{id}/publish")
    public QuizSummary publish(@PathVariable @Positive long id, @RequestBody(required = false) QuizInput input) {
        return quizzes.publish(id, input);
    }

    @PostMapping("/{id}/hide")
    public QuizSummary hide(@PathVariable @Positive long id) {
        return quizzes.hide(id);
    }
}
