package stu.edu.vn.englishbackend.daily;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import stu.edu.vn.englishbackend.api.ApiError;
import stu.edu.vn.englishbackend.daily.DailyPlanService.*;

@RestController
@RequestMapping("/api/v1/me")
@SecurityRequirement(name = "bearerAuth")
public class DailyPlanController {
    private final DailyPlanService plans;

    public DailyPlanController(DailyPlanService plans) {
        this.plans = plans;
    }

    @PostMapping("/daily-plans/today")
    public DailyPlan today(@AuthenticationPrincipal Jwt jwt) {
        return plans.today(owner(jwt));
    }

    @PutMapping("/daily-plans/{planId}/difficulty")
    public DailyPlan upgrade(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long planId,
                             @Valid @RequestBody Upgrade request) {
        return plans.upgrade(owner(jwt), planId, Difficulty.valueOf(request.difficulty()));
    }

    @PostMapping("/study-sessions")
    public StudyStart startStudy(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StartStudy request) {
        return plans.startStudy(owner(jwt), sessionId(request.sessionId()));
    }

    @PutMapping("/study-sessions/{sessionId}/heartbeats/{sequence}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void heartbeat(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId,
                          @PathVariable @Positive long sequence) {
        plans.heartbeat(owner(jwt), sessionId(sessionId), sequence);
    }

    @PostMapping("/flashcard-sessions")
    public Flashcards start(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StartFlashcards request) {
        return plans.startFlashcards(owner(jwt), sessionId(request.sessionId()), request.topicId());
    }

    @PutMapping("/flashcard-sessions/{sessionId}/completion")
    public FlashcardCompletion finish(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId,
                                      @Valid @RequestBody FinishFlashcards request) {
        return plans.finishFlashcards(owner(jwt), sessionId(sessionId), request.reviewedVocabularyIds());
    }

    @GetMapping("/earned-xp")
    public java.util.Map<String, Long> earnedXp(@AuthenticationPrincipal Jwt jwt) {
        return java.util.Map.of("earnedXp", plans.earnedXp(owner(jwt)));
    }

    @GetMapping("/point-transactions")
    public List<PointTransaction> points(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Positive Long beforeId,
                                         @RequestParam(defaultValue = "50") @Positive @Max(100) int limit) {
        return plans.points(owner(jwt), beforeId, limit);
    }

    @ExceptionHandler(DailyPlanService.Conflict.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError conflict(DailyPlanService.Conflict error) {
        return new ApiError("CONFLICT", error.getMessage());
    }

    private static long owner(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    private static UUID sessionId(String value) {
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) return id;
        } catch (IllegalArgumentException ignored) {
            // Report a consistent validation error for both malformed and noncanonical IDs.
        }
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Mã phiên không hợp lệ.");
    }

    public record Upgrade(@NotNull @Pattern(regexp = "EASY|MEDIUM|HARD") String difficulty) {}
    public record StartStudy(@NotNull String sessionId) {}
    public record StartFlashcards(@NotNull String sessionId, @Positive long topicId) {}
    public record FinishFlashcards(@NotEmpty List<@NotNull @Positive Long> reviewedVocabularyIds) {}
}
