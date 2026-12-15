package stu.edu.vn.englishbackend.notebook;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import stu.edu.vn.englishbackend.content.Vocabulary;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/me/notebook")
@SecurityRequirement(name = "bearerAuth")
public class NotebookController {
    private final NotebookService notebook;

    public NotebookController(NotebookService notebook) {
        this.notebook = notebook;
    }

    @GetMapping
    public List<Vocabulary> words(@AuthenticationPrincipal Jwt jwt) {
        return notebook.words(Long.parseLong(jwt.getSubject()));
    }

    @PutMapping("/{wordId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long wordId) {
        notebook.save(Long.parseLong(jwt.getSubject()), wordId);
    }

    @DeleteMapping("/{wordId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long wordId) {
        notebook.remove(Long.parseLong(jwt.getSubject()), wordId);
    }

    @GetMapping("/ai-words")
    public List<NotebookService.AiWord> aiWords(@AuthenticationPrincipal Jwt jwt) {
        return notebook.aiWords(Long.parseLong(jwt.getSubject()));
    }

    @PutMapping("/ai-words/{word}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveAiWord(@AuthenticationPrincipal Jwt jwt, @PathVariable String word, @RequestBody JsonNode request) {
        notebook.saveAiWord(Long.parseLong(jwt.getSubject()), word, request);
    }

    @DeleteMapping("/ai-words/{word}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeAiWord(@AuthenticationPrincipal Jwt jwt, @PathVariable String word) {
        notebook.removeAiWord(Long.parseLong(jwt.getSubject()), word);
    }
}
