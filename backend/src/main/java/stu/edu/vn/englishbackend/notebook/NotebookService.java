package stu.edu.vn.englishbackend.notebook;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import stu.edu.vn.englishbackend.ai.AiInput;
import stu.edu.vn.englishbackend.content.ContentRepository;
import stu.edu.vn.englishbackend.content.Vocabulary;
import tools.jackson.databind.JsonNode;

@Service
public class NotebookService {
    private final NotebookRepository notebook;

    private final ContentRepository content;

    public NotebookService(NotebookRepository notebook, ContentRepository content) {
        this.notebook = notebook;
        this.content = content;
    }

    public List<Vocabulary> words(long userId) {
        return notebook.words(userId);
    }

    @Transactional
    public void save(long userId, long wordId) {
        // Hold publication state until the notebook entry commits.
        if (!notebook.lockPublishedWord(wordId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy từ vựng.");
        }
        notebook.save(userId, wordId);
    }

    public void remove(long userId, long wordId) {
        notebook.remove(userId, wordId);
    }

    public List<AiWord> aiWords(long userId) {
        return notebook.aiWords(userId);
    }

    @Transactional
    public void saveAiWord(long userId, String submittedWord, JsonNode request) {
        String word = AiInput.word(submittedWord);
        String normalizedWord = AiInput.normalizedWord(word);
        var snapshot = new AiWord(word, snapshotText(request, "meaningVi"),
                snapshotText(request, "exampleEn"), snapshotText(request, "exampleVi"));
        if (notebook.hasAiWord(userId, normalizedWord)) return;

        var publishedId = content.publishedWordId(normalizedWord);
        if (publishedId.isPresent() && notebook.lockPublishedWord(publishedId.get())) {
            notebook.save(userId, publishedId.get());
        } else {
            notebook.saveAiWord(userId, normalizedWord, snapshot);
        }
    }

    public void removeAiWord(long userId, String word) {
        notebook.removeAiWord(userId, AiInput.normalizedWord(AiInput.word(word)));
    }

    private static String snapshotText(JsonNode request, String field) {
        String value = AiInput.trim(AiInput.text(request, field));
        if (value.isEmpty() || value.codePointCount(0, value.length()) > 500) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Nghĩa và ví dụ phải dài từ 1 đến 500 ký tự.");
        }
        return value;
    }

    public record AiWord(String word, String meaningVi, String exampleEn, String exampleVi) {}
}
