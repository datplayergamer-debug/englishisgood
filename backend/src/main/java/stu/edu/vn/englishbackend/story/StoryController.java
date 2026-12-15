package stu.edu.vn.englishbackend.story;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import static stu.edu.vn.englishbackend.story.StoryDtos.*;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
public class StoryController {
    private final StoryService stories;
    private final StoryAttemptService attempts;

    public StoryController(StoryService stories, StoryAttemptService attempts) {
        this.stories = stories;
        this.attempts = attempts;
    }

    @GetMapping("/topics/{id}/stories")
    public List<Summary> list(@PathVariable @Positive long id) {
        return stories.list(id);
    }

    @GetMapping("/stories/{id}")
    public Story read(@PathVariable @Positive long id) {
        return stories.read(id);
    }

    @GetMapping("/stories/{id}/test")
    public StoryTest test(@PathVariable @Positive long id, @RequestParam(defaultValue = "") String mode) {
        return stories.test(id, Mode.parse(mode));
    }

    @PostMapping("/story-attempts")
    public StoryResult submit(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return attempts.submit(Long.parseLong(jwt.getSubject()), body);
    }
}
