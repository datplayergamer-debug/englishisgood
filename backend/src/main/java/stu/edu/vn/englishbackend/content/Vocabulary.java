package stu.edu.vn.englishbackend.content;

import java.sql.ResultSet;
import java.sql.SQLException;

public record Vocabulary(long id, long topicId, String word, String phonetic,
                         String meaningVi, String exampleEn, String exampleVi) {
    public static final String COLUMNS =
            "v.id, v.topic_id, v.word, v.phonetic, v.meaning_vi, v.example_en, v.example_vi";

    public static Vocabulary read(ResultSet row, int rowNumber) throws SQLException {
        return new Vocabulary(row.getLong("id"), row.getLong("topic_id"), row.getString("word"),
                row.getString("phonetic"), row.getString("meaning_vi"), row.getString("example_en"),
                row.getString("example_vi"));
    }
}
