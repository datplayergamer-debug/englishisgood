package stu.edu.vn.englishbackend.content;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class ContentRepository {
    private static final String TOPIC_PUBLISHED = "t.status = 'PUBLISHED'";
    private static final String WORD_PUBLISHED = "v.status = 'PUBLISHED'";
    public static final String PUBLISHED = TOPIC_PUBLISHED + " AND " + WORD_PUBLISHED;

    private final JdbcTemplate jdbc;

    public ContentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Topic> topics() {
        return jdbc.query("""
                SELECT t.id, t.name, t.description, COUNT(v.id) AS word_count
                FROM topics t JOIN vocabulary v ON v.topic_id = t.id
                WHERE %s
                GROUP BY t.id, t.name, t.description
                ORDER BY t.id
                """.formatted(PUBLISHED), (row, index) -> new Topic(
                row.getLong("id"), row.getString("name"), row.getString("description"), row.getLong("word_count")));
    }

    public List<Vocabulary> vocabulary(long topicId) {
        return jdbc.query("""
                SELECT %s
                FROM topics t LEFT JOIN vocabulary v ON v.topic_id = t.id AND %s
                WHERE t.id = ? AND %s
                ORDER BY v.id
                """.formatted(Vocabulary.COLUMNS, WORD_PUBLISHED, TOPIC_PUBLISHED), rows -> {
            if (!rows.next()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chủ đề.");
            if (rows.getObject("id") == null) return List.of();
            List<Vocabulary> words = new ArrayList<>();
            do {
                words.add(Vocabulary.read(rows, words.size()));
            } while (rows.next());
            return words;
        }, topicId);
    }

    public Optional<Long> publishedWordId(String normalizedWord) {
        return jdbc.query("""
                SELECT v.id FROM vocabulary v JOIN topics t ON t.id = v.topic_id
                WHERE %s AND CAST(LOWER(REGEXP_REPLACE(v.word, '^[[:space:]]+|[[:space:]]+$', '')) AS BINARY)
                    = CAST(? AS BINARY)
                ORDER BY v.id LIMIT 1
                """.formatted(PUBLISHED), (row, index) -> row.getLong(1), normalizedWord).stream().findFirst();
    }

    public record Topic(long id, String name, String description, long wordCount) {}
}
