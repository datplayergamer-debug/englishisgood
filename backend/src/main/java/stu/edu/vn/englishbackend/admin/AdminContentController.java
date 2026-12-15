package stu.edu.vn.englishbackend.admin;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import static stu.edu.vn.englishbackend.admin.AdminDtos.*;

@RestController
@RequestMapping("/api/v1/admin")
@SecurityRequirement(name = "bearerAuth")
public class AdminContentController {
    private final AdminContentService content;
    private final VocabularyImportService vocabularyImport;

    public AdminContentController(AdminContentService content, VocabularyImportService vocabularyImport) {
        this.content = content;
        this.vocabularyImport = vocabularyImport;
    }

    @GetMapping("/topics")
    public List<Topic> topics() {
        return content.topics();
    }

    @PostMapping("/topics")
    @ResponseStatus(HttpStatus.CREATED)
    public Topic createTopic(@RequestBody TopicInput input) {
        return content.createTopic(input);
    }

    @PutMapping("/topics/{id}")
    public Topic updateTopic(@PathVariable @Positive long id, @RequestBody TopicInput input) {
        return content.updateTopic(id, input);
    }

    @DeleteMapping("/topics/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTopic(@PathVariable @Positive long id) {
        content.deleteTopic(id);
    }

    @GetMapping("/vocabulary")
    public List<Word> words(@RequestParam(required = false) @Positive Long topicId) {
        return content.words(topicId);
    }

    @PostMapping("/vocabulary")
    @ResponseStatus(HttpStatus.CREATED)
    public Word createWord(@RequestBody WordInput input) {
        return content.createWord(input);
    }

    @PostMapping("/vocabulary/import/preview")
    public VocabularyImportService.Result previewImport(@RequestBody VocabularyImportService.Input input) {
        return vocabularyImport.process(input, false);
    }

    @PostMapping("/vocabulary/import")
    public VocabularyImportService.Result importWords(@RequestBody VocabularyImportService.Input input) {
        return vocabularyImport.process(input, true);
    }

    @PutMapping("/vocabulary/{id}")
    public Word updateWord(@PathVariable @Positive long id, @RequestBody WordInput input) {
        return content.updateWord(id, input);
    }

    @DeleteMapping("/vocabulary/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWord(@PathVariable @Positive long id) {
        content.deleteWord(id);
    }
}
