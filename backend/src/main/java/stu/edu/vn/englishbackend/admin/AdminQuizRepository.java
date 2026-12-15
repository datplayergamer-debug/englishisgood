package stu.edu.vn.englishbackend.admin;

import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import stu.edu.vn.englishbackend.admin.AdminDtos.Status;

import static stu.edu.vn.englishbackend.admin.AdminQuizDtos.*;

@Repository
public class AdminQuizRepository {
    private static final String QUIZZES = """
            SELECT q.id, q.topic_id, q.title, q.status, q.replaces_quiz_id,
                q.published_at IS NOT NULL AS ever_published,
                EXISTS(SELECT 1 FROM quizzes WHERE replaces_quiz_id = q.id AND published_at IS NOT NULL) AS superseded,
                (SELECT COUNT(*) FROM quiz_questions WHERE quiz_id = q.id) AS question_count
            FROM quizzes q JOIN topics t ON t.id = q.topic_id
            WHERE q.deleted_at IS NULL AND t.deleted_at IS NULL
            """;
    private static final RowMapper<QuizSummary> SUMMARY = (row, index) -> new QuizSummary(
            row.getLong("id"), row.getLong("topic_id"), row.getString("title"),
            Status.valueOf(row.getString("status")), row.getObject("replaces_quiz_id", Long.class),
            row.getBoolean("ever_published"), row.getBoolean("superseded"), row.getInt("question_count"));

    private final JdbcTemplate jdbc;
    private final SimpleJdbcInsert quizInsert;

    public AdminQuizRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        quizInsert = new SimpleJdbcInsert(jdbc).withTableName("quizzes")
                .usingColumns("topic_id", "title", "replaces_quiz_id").usingGeneratedKeyColumns("id")
                .withoutTableColumnMetaDataAccess();
    }

    List<QuizSummary> list(Long topicId) {
        if (topicId == null) return jdbc.query(QUIZZES + "ORDER BY q.id DESC", SUMMARY);
        return jdbc.query(QUIZZES + "AND q.topic_id = ? ORDER BY q.id DESC", SUMMARY, topicId);
    }

    QuizSummary quiz(long id) {
        try {
            return jdbc.queryForObject(QUIZZES + "AND q.id = ?", SUMMARY, id);
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    List<Question> questions(long quizId) {
        return jdbc.query("""
                SELECT prompt, option_a, option_b, option_c, option_d, correct_key, explanation
                FROM quiz_questions WHERE quiz_id = ? ORDER BY position
                """, (row, index) -> new Question(row.getString("prompt"), row.getString("option_a"),
                row.getString("option_b"), row.getString("option_c"), row.getString("option_d"),
                row.getString("correct_key"), row.getString("explanation")), quizId);
    }

    Long successor(long quizId) {
        return jdbc.query("SELECT id FROM quizzes WHERE replaces_quiz_id = ?",
                (row, index) -> row.getLong("id"), quizId).stream().findFirst().orElse(null);
    }

    long insert(long topicId, String title, Long replacesQuizId) {
        return quizInsert.executeAndReturnKey(new MapSqlParameterSource()
                .addValue("topic_id", topicId).addValue("title", title)
                .addValue("replaces_quiz_id", replacesQuizId)).longValue();
    }

    void copyQuestions(long originalId, long draftId) {
        jdbc.update("""
                INSERT INTO quiz_questions (quiz_id, position, prompt, option_a, option_b, option_c, option_d,
                    correct_key, explanation)
                SELECT ?, position, prompt, option_a, option_b, option_c, option_d, correct_key, explanation
                FROM quiz_questions WHERE quiz_id = ?
                """, draftId, originalId);
    }

    void save(long id, QuizInput input) {
        jdbc.update("UPDATE quizzes SET title = ? WHERE id = ?", input.title(), id);
        jdbc.update("DELETE FROM quiz_questions WHERE quiz_id = ?", id);
        insertQuestions(id, input.questions());
    }

    void insertQuestions(long id, List<Question> questions) {
        var rows = new ArrayList<Object[]>(questions.size());
        int position = 1;
        for (Question question : questions) {
            rows.add(new Object[]{id, position++, question.prompt(), question.optionA(), question.optionB(),
                    question.optionC(), question.optionD(), question.correctKey(), question.explanation()});
        }
        jdbc.batchUpdate("""
                INSERT INTO quiz_questions (quiz_id, position, prompt, option_a, option_b, option_c, option_d,
                    correct_key, explanation)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, rows);
    }

    void publish(long id) {
        jdbc.update("""
                UPDATE quizzes SET status = 'PUBLISHED', published_at = COALESCE(published_at, UTC_TIMESTAMP(3))
                WHERE id = ?
                """, id);
    }

    void deleteDraft(long id) {
        jdbc.update("DELETE FROM quiz_questions WHERE quiz_id = ?", id);
        jdbc.update("DELETE FROM quizzes WHERE id = ?", id);
    }

    void deletePublished(long id) {
        jdbc.update("UPDATE quizzes SET status = 'HIDDEN', deleted_at = UTC_TIMESTAMP(3) WHERE id = ?", id);
    }

    void hide(long id) {
        jdbc.update("UPDATE quizzes SET status = 'HIDDEN' WHERE id = ?", id);
    }
}
