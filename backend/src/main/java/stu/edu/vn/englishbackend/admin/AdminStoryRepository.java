package stu.edu.vn.englishbackend.admin;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

import static stu.edu.vn.englishbackend.admin.AdminStoryService.StorySummary;

@Repository
class AdminStoryRepository {
    private static final String SUMMARY = """
            SELECT s.id, s.topic_id, t.name, s.title, s.status, s.replaces_story_id, s.body_template, s.translation_vi,
                   (s.ever_published OR s.status <> 'DRAFT') AS ever_published,
                   EXISTS(SELECT 1 FROM stories next WHERE next.replaces_story_id = s.id
                          AND (next.ever_published OR next.status <> 'DRAFT')) AS superseded
            FROM stories s JOIN topics t ON t.id = s.topic_id
            WHERE s.deleted_at IS NULL AND t.deleted_at IS NULL
            """;
    private static final RowMapper<StorySummary> SUMMARY_ROW = (row, index) -> new StorySummary(
            row.getLong("id"), row.getLong("topic_id"), row.getString("name"), row.getString("title"),
            row.getString("status"), row.getObject("replaces_story_id", Long.class),
            row.getBoolean("ever_published"), row.getBoolean("superseded"));

    record StoredStory(StorySummary summary, String template, String translationVi) {}
    record StoredKeyword(int number, long vocabularyId, String answer) {}

    private final JdbcTemplate jdbc;
    private final SimpleJdbcInsert insert;

    AdminStoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.insert = new SimpleJdbcInsert(jdbc).withTableName("stories")
                .usingColumns("topic_id", "replaces_story_id", "title", "body_template", "translation_vi", "sentence_count")
                .usingGeneratedKeyColumns("id").withoutTableColumnMetaDataAccess();
    }

    List<StorySummary> list() {
        return jdbc.query(SUMMARY + "ORDER BY s.id DESC", SUMMARY_ROW);
    }

    StoredStory story(long id) {
        return jdbc.query(SUMMARY + "AND s.id = ?", (row, index) ->
                new StoredStory(SUMMARY_ROW.mapRow(row, index), row.getString("body_template"), row.getString("translation_vi")), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    List<StoredKeyword> keywords(long id) {
        return jdbc.query("""
                SELECT blank_number, vocabulary_id, answer_form FROM story_keywords
                WHERE story_id = ? ORDER BY blank_number
                """, (row, index) -> new StoredKeyword(row.getInt("blank_number"), row.getLong("vocabulary_id"),
                row.getString("answer_form")), id);
    }

    Long successor(long id) {
        return jdbc.queryForList("SELECT id FROM stories WHERE replaces_story_id = ?", Long.class, id)
                .stream().findFirst().orElse(null);
    }

    long insert(long topicId, Long replacesId, String title, String template, String translationVi, int sentenceCount) {
        return insert.executeAndReturnKey(new MapSqlParameterSource()
                .addValue("topic_id", topicId).addValue("replaces_story_id", replacesId)
                .addValue("title", title).addValue("body_template", template)
                .addValue("translation_vi", translationVi).addValue("sentence_count", sentenceCount)).longValue();
    }

    void save(long id, String title, String template, String translationVi, int sentenceCount) {
        jdbc.update("UPDATE stories SET title = ?, body_template = ?, translation_vi = ?, sentence_count = ? WHERE id = ?",
                title, template, translationVi, sentenceCount, id);
    }

    void replaceKeywords(long id, long topicId, List<StoredKeyword> keywords) {
        jdbc.update("DELETE FROM story_keywords WHERE story_id = ?", id);
        if (keywords.isEmpty()) return;
        jdbc.batchUpdate("""
                INSERT INTO story_keywords (story_id, topic_id, blank_number, vocabulary_id, answer_form)
                VALUES (?, ?, ?, ?, ?)
                """, keywords.stream().map(key -> new Object[]{id, topicId, key.number(), key.vocabularyId(), key.answer()}).toList());
    }

    void publish(long id, int sentenceCount) {
        jdbc.update("""
                UPDATE stories SET status = 'PUBLISHED', ever_published = TRUE, sentence_count = ? WHERE id = ?
                """, sentenceCount, id);
    }

    void deleteDraft(long id) {
        jdbc.update("DELETE FROM story_keywords WHERE story_id = ?", id);
        jdbc.update("DELETE FROM stories WHERE id = ?", id);
    }

    void deletePublished(long id) {
        jdbc.update("UPDATE stories SET status = 'HIDDEN', deleted_at = UTC_TIMESTAMP(3) WHERE id = ?", id);
    }

    void hide(long id) {
        jdbc.update("UPDATE stories SET status = 'HIDDEN', ever_published = TRUE WHERE id = ?", id);
    }
}
