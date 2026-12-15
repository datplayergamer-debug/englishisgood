package stu.edu.vn.englishbackend.notebook;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import stu.edu.vn.englishbackend.content.ContentRepository;
import stu.edu.vn.englishbackend.content.Vocabulary;

@Repository
public class NotebookRepository {
    private final JdbcTemplate jdbc;

    public NotebookRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Vocabulary> words(long userId) {
        return jdbc.query("""
                SELECT %s
                FROM notebook_entries n
                JOIN vocabulary v ON v.id = n.vocabulary_id
                JOIN topics t ON t.id = v.topic_id
                WHERE n.user_id = ? AND %s
                ORDER BY n.saved_at DESC, n.vocabulary_id DESC
                """.formatted(Vocabulary.COLUMNS, ContentRepository.PUBLISHED), Vocabulary::read, userId);
    }

    boolean lockPublishedWord(long wordId) {
        return !jdbc.queryForList("""
                SELECT v.id FROM vocabulary v JOIN topics t ON t.id = v.topic_id
                WHERE v.id = ? AND %s
                FOR SHARE
                """.formatted(ContentRepository.PUBLISHED), Long.class, wordId).isEmpty();
    }

    void save(long userId, long wordId) {
        jdbc.update("""
                INSERT INTO notebook_entries (user_id, vocabulary_id) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE saved_at = saved_at
                """, userId, wordId);
    }

    public void remove(long userId, long wordId) {
        jdbc.update("DELETE FROM notebook_entries WHERE user_id = ? AND vocabulary_id = ?", userId, wordId);
    }

    List<NotebookService.AiWord> aiWords(long userId) {
        return jdbc.query("""
                SELECT word, meaning_vi, example_en, example_vi
                FROM notebook_ai_words WHERE user_id = ?
                ORDER BY saved_at DESC, normalized_word
                """, (row, index) -> new NotebookService.AiWord(
                row.getString("word"), row.getString("meaning_vi"),
                row.getString("example_en"), row.getString("example_vi")), userId);
    }

    boolean hasAiWord(long userId, String normalizedWord) {
        return !jdbc.queryForList("SELECT 1 FROM notebook_ai_words WHERE user_id = ? AND normalized_word = ?",
                Integer.class, userId, normalizedWord).isEmpty();
    }

    void saveAiWord(long userId, String normalizedWord, NotebookService.AiWord entry) {
        jdbc.update("""
                INSERT INTO notebook_ai_words (user_id, normalized_word, word, meaning_vi, example_en, example_vi)
                VALUES (?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE saved_at = saved_at
                """, userId, normalizedWord, entry.word(), entry.meaningVi(), entry.exampleEn(), entry.exampleVi());
    }

    void removeAiWord(long userId, String normalizedWord) {
        jdbc.update("DELETE FROM notebook_ai_words WHERE user_id = ? AND normalized_word = ?", userId, normalizedWord);
    }
}
