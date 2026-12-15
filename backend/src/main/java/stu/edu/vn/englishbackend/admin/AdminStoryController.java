package stu.edu.vn.englishbackend.admin;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import stu.edu.vn.englishbackend.admin.AdminStoryService.Preview;
import stu.edu.vn.englishbackend.admin.AdminStoryService.StoryDetail;
import stu.edu.vn.englishbackend.admin.AdminStoryService.StoryInput;
import stu.edu.vn.englishbackend.admin.AdminStoryService.StorySummary;
import stu.edu.vn.englishbackend.ai.StoryGenerationService;

@RestController
@RequestMapping("/api/v1/admin/stories")
@SecurityRequirement(name = "bearerAuth")
public class AdminStoryController {
    private final AdminStoryService stories;

    private final StoryGenerationService generation;

    public AdminStoryController(AdminStoryService stories, StoryGenerationService generation) {
        this.stories = stories;
        this.generation = generation;
    }

    @GetMapping
    public List<StorySummary> list() {
        return stories.list();
    }

    @GetMapping("/{id}")
    public StoryDetail detail(@PathVariable @Positive long id) {
        return stories.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StoryDetail create(@RequestBody StoryInput input) {
        return stories.create(input);
    }

    public record GenerateStory(@Positive long topicId) {}

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public StoryDetail generate(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GenerateStory input) {
        return stories.createGenerated(generation.buildDraft(Long.parseLong(jwt.getSubject()), input.topicId()));
    }

    @PutMapping("/{id}")
    public StoryDetail save(@PathVariable @Positive long id, @RequestBody StoryInput input) {
        return stories.save(id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable @Positive long id) {
        stories.delete(id);
    }

    @PostMapping("/{id}/draft")
    public StoryDetail draft(@PathVariable @Positive long id) {
        return stories.draft(id);
    }

    @PostMapping("/{id}/publish")
    public StorySummary publish(@PathVariable @Positive long id, @RequestBody(required = false) StoryInput input) {
        return stories.publish(id, input);
    }

    @PostMapping("/{id}/hide")
    public StorySummary hide(@PathVariable @Positive long id) {
        return stories.hide(id);
    }

    @PostMapping("/preview")
    public Preview preview(@RequestBody StoryInput input) {
        return stories.preview(input);
    }
}
