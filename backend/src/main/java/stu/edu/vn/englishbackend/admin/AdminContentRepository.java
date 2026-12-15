package stu.edu.vn.englishbackend.admin;

import java.util.List;
import java.util.function.Supplier;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

import static stu.edu.vn.englishbackend.admin.AdminDtos.*;

@Repository
public class AdminContentRepository {
    private static final String TOPICS = """
            SELECT t.id, t.name, t.description, t.status,
                (SELECT COUNT(*) FROM vocabulary v WHERE v.topic_id = t.id AND v.status = 'PUBLISHED') AS published_count
            FROM topics t
            WHERE t.deleted_at IS NULL
            """;
    private static final String WORDS = """
            SELECT v.id, v.topic_id, v.word, v.phonetic, v.meaning_vi, v.example_en, v.example_vi, v.status
            FROM vocabulary v JOIN topics t ON t.id = v.topic_id
            WHERE v.deleted_at IS NULL AND t.deleted_at IS NULL
            """;
    private static final RowMapper<Topic> TOPIC_ROW = (row, index) -> new Topic(
            row.getLong("id"), row.getString("name"), row.getString("description"),
            Status.valueOf(row.getString("status")), row.getLong("published_count"));
    private static final RowMapper<Word> WORD_ROW = (row, index) -> new Word(
            row.getLong("id"), row.getLong("topic_id"), row.getString("word"), row.getString("phonetic"),
            row.getString("meaning_vi"), row.getString("example_en"), row.getString("example_vi"),
            Status.valueOf(row.getString("status")));

    private final JdbcTemplate jdbc;
    private final SimpleJdbcInsert topicInsert;
    private final SimpleJdbcInsert wordInsert;

    public AdminContentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        topicInsert = new SimpleJdbcInsert(jdbc).withTableName("topics")
                .usingColumns("name", "description").usingGeneratedKeyColumns("id")
                .withoutTableColumnMetaDataAccess();
        wordInsert = new SimpleJdbcInsert(jdbc).withTableName("vocabulary")
                .usingColumns("topic_id", "word", "phonetic", "meaning_vi", "example_en", "example_vi")
                .usingGeneratedKeyColumns("id").withoutTableColumnMetaDataAccess();
    }

    public List<Topic> topics() {
        return jdbc.query(TOPICS + "ORDER BY t.id DESC", TOPIC_ROW);
    }

    public List<Word> words(Long topicId) {
        if (topicId == null) return jdbc.query(WORDS + "ORDER BY v.id DESC", WORD_ROW);
        return jdbc.query(WORDS + "AND v.topic_id = ? ORDER BY v.id DESC", WORD_ROW, topicId);
    }

    Topic insertTopic(TopicInput input) {
        var values = new MapSqlParameterSource()
                .addValue("name", input.name()).addValue("description", input.description());
        return topic(topicInsert.executeAndReturnKey(values).longValue());
    }

    Topic updateTopic(long id, TopicInput input, Status status) {
        jdbc.update("UPDATE topics SET name = ?, description = ?, status = ? WHERE id = ?",
                input.name(), input.description(), status.name(), id);
        return topic(id);
    }

    Word insertWord(WordInput input) {
        var values = new MapSqlParameterSource()
                .addValue("topic_id", input.topicId()).addValue("word", input.word())
                .addValue("phonetic", input.phonetic()).addValue("meaning_vi", input.meaningVi())
                .addValue("example_en", input.exampleEn()).addValue("example_vi", input.exampleVi());
        return word(wordInsert.executeAndReturnKey(values).longValue());
    }

    Word updateWord(long id, WordInput input, Status status) {
        jdbc.update("""
                UPDATE vocabulary SET word = ?, phonetic = ?, meaning_vi = ?, example_en = ?, example_vi = ?, status = ?
                WHERE id = ?
                """, input.word(), input.phonetic(), input.meaningVi(), input.exampleEn(), input.exampleVi(),
                status.name(), id);
        return word(id);
    }

    Status lockTopic(long id) {
        // Publication checks and word writes share the parent row lock.
        return Status.valueOf(requiredRow(() -> jdbc.queryForObject(
                "SELECT status FROM topics WHERE id = ? AND deleted_at IS NULL FOR UPDATE", String.class, id), "chủ đề"));
    }

    Status lockWord(long id) {
        return Status.valueOf(requiredRow(() -> jdbc.queryForObject(
                "SELECT status FROM vocabulary WHERE id = ? AND deleted_at IS NULL FOR UPDATE", String.class, id), "từ vựng"));
    }

    Topic topic(long id) {
        return requiredRow(() -> jdbc.queryForObject(TOPICS + "AND t.id = ?", TOPIC_ROW, id), "chủ đề");
    }

    Word word(long id) {
        return requiredRow(() -> jdbc.queryForObject(WORDS + "AND v.id = ?", WORD_ROW, id), "từ vựng");
    }

    void deleteTopic(long id) {
        jdbc.update("UPDATE topics SET status = 'HIDDEN', deleted_at = UTC_TIMESTAMP(3) WHERE id = ?", id);
    }

    void deleteWord(long id) {
        jdbc.update("UPDATE vocabulary SET status = 'HIDDEN', deleted_at = UTC_TIMESTAMP(3) WHERE id = ?", id);
    }

    private static <T> T requiredRow(Supplier<T> query, String entity) {
        try {
            return query.get();
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy " + entity + ".");
        }
    }
}
