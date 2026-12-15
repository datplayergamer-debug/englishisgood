package stu.edu.vn.englishbackend.story;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static stu.edu.vn.englishbackend.story.StoryDtos.*;

@Service
public class StoryService {
    private static final Pattern MARKER = Pattern.compile("\\{\\{([1-9][0-9]*)}}");
    private static final String PUBLISHED = """
            FROM stories s JOIN topics t ON t.id = s.topic_id
            WHERE s.status = 'PUBLISHED' AND t.status = 'PUBLISHED'
            """;
    private final JdbcTemplate jdbc;

    public StoryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<Summary> list(long topicId) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM topics WHERE id=? AND status='PUBLISHED')", Boolean.class, topicId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return jdbc.query("""
                SELECT s.id, s.topic_id, s.title,
                       (SELECT COUNT(*) FROM story_keywords WHERE story_id=s.id) AS keyword_count
                """ + PUBLISHED + "AND s.topic_id=? ORDER BY s.id",
                (row, index) -> new Summary(row.getLong("id"), row.getLong("topic_id"), row.getString("title"),
                        row.getInt("keyword_count")), topicId);
    }

    @Transactional(readOnly = true)
    public Story read(long storyId) {
        Content content = published(storyId);
        var matcher = MARKER.matcher(content.template());
        var text = new StringBuilder();
        var keywords = new ArrayList<Keyword>();
        int cursor = 0;
        for (Key key : content.keys()) {
            matcher.find();
            text.append(content.template(), cursor, matcher.start());
            int start = text.length();
            text.append(key.answer());
            if (!key.vocabularyDeleted()) {
                keywords.add(new Keyword(key.id(), key.vocabularyId(), start, text.length()));
            }
            cursor = matcher.end();
        }
        text.append(content.template(), cursor, content.template().length());
        return new Story(storyId, content.topicId(), content.title(), text.toString(), content.translationVi(), content.keys().size(), keywords);
    }

    @Transactional(readOnly = true)
    public StoryTest test(long storyId, Mode mode) {
        Content content = published(storyId);
        var blanks = content.keys().stream().map(key -> new StoryBlank(key.id(), key.position())).toList();
        List<String> wordBank = null;
        if (mode == Mode.EASY) {
            wordBank = new ArrayList<>(content.keys().stream().map(key -> key.answer()).toList());
            Collections.shuffle(wordBank);
        }
        return new StoryTest(storyId, mode, content.template(), blanks, wordBank);
    }

    Content published(long storyId) {
        var story = jdbc.query("""
                SELECT s.topic_id, s.title, s.body_template, s.translation_vi
                """ + PUBLISHED + "AND s.id=?",
                (row, index) -> new StoryRow(row.getLong("topic_id"), row.getString("title"),
                        row.getString("body_template"), row.getString("translation_vi")), storyId)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new Content(story.topicId(), story.title(), story.template(), story.translationVi(), keys(storyId));
    }

    private List<Key> keys(long storyId) {
        return jdbc.query("""
                SELECT k.id, k.vocabulary_id, k.blank_number, k.answer_form, v.deleted_at IS NOT NULL AS vocabulary_deleted
                FROM story_keywords k JOIN vocabulary v ON v.id=k.vocabulary_id
                WHERE k.story_id=? ORDER BY k.blank_number
                """, (row, index) -> new Key(row.getLong("id"), row.getLong("vocabulary_id"),
                row.getInt("blank_number"), row.getString("answer_form"), row.getBoolean("vocabulary_deleted")), storyId);
    }

    private record StoryRow(long topicId, String title, String template, String translationVi) {}
    record Key(long id, long vocabularyId, int position, String answer, boolean vocabularyDeleted) {}
    record Content(long topicId, String title, String template, String translationVi, List<Key> keys) {
        Content {
            var positions = MARKER.matcher(template).results().map(match -> match.group(1)).toList();
            String unmarked = MARKER.matcher(template).replaceAll("");
            if (keys.size() < 5 || !positions.equals(keys.stream().map(key -> Integer.toString(key.position())).toList())
                    || unmarked.contains("{{") || unmarked.contains("}}")) {
                throw new IllegalStateException("Invalid published story template");
            }
        }
    }
}
