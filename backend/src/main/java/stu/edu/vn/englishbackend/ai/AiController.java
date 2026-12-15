package stu.edu.vn.englishbackend.ai;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/ai")
@SecurityRequirement(name = "bearerAuth")
public class AiController {
    private final AiService ai;

    AiController(AiService ai) {
        this.ai = ai;
    }

    @PostMapping("/word-lookup")
    AiService.AIWordResult lookup(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode request) {
        return ai.lookup(Long.parseLong(jwt.getSubject()), request);
    }

    @PostMapping("/sentence-feedback")
    AiService.SentenceFeedback feedback(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode request) {
        return ai.feedback(Long.parseLong(jwt.getSubject()), request);
    }
}
