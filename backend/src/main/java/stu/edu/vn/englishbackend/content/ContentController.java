package stu.edu.vn.englishbackend.content;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/topics")
@SecurityRequirement(name = "bearerAuth")
public class ContentController {
    private final ContentRepository content;

    public ContentController(ContentRepository content) {
        this.content = content;
    }

    @GetMapping
    public List<ContentRepository.Topic> topics() {
        return content.topics();
    }

    @GetMapping("/{id}/vocabulary")
    public List<Vocabulary> vocabulary(@PathVariable @Positive long id) {
        return content.vocabulary(id);
    }
}
