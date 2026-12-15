package stu.edu.vn.englishbackend.admin;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import static stu.edu.vn.englishbackend.admin.AdminDtos.*;

@Service
public class VocabularyImportService {
    private static final int MAX_ENTRIES = 2_000;
    private static final Pattern COMMIT = Pattern.compile("[0-9a-fA-F]{40}");
    private static final Pattern SOURCE_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._~-]{0,119}");

    public record Input(long topicId, String sourceCommit, JsonNode entries) {}
    public enum State { NEW, RESTORE, DUPLICATE, ERROR }
    public record Row(int number, String word, State state, String message) {}
    public record Result(int newCount, int restorableCount, int duplicateCount, int errorCount,
                         int importedCount, List<Row> rows) {}

    private final AdminContentRepository content;
    private final JdbcTemplate jdbc;

    VocabularyImportService(AdminContentRepository content, JdbcTemplate jdbc) {
        this.content = content;
        this.jdbc = jdbc;
    }

    @Transactional
    public Result process(Input input, boolean save) {
        if (input.topicId() <= 0) throw invalid("Hãy chọn chủ đề đích hợp lệ.");
        if (input.entries() == null || !input.entries().isArray() || input.entries().isEmpty()
                || input.entries().size() > MAX_ENTRIES) {
            throw invalid("Chọn từ 1 đến " + MAX_ENTRIES + " mục từ cho mỗi lần nhập.");
        }
        String commit = input.sourceCommit();
        if (commit != null && !commit.isBlank() && !COMMIT.matcher(commit).matches()) {
            throw invalid("Mã commit nguồn phải gồm 40 ký tự hệ thập lục phân.");
        }
        String sourceCommit = commit == null || commit.isBlank() ? null : commit.toLowerCase(Locale.ROOT);

        if (save) content.lockTopic(input.topicId());
        else content.topic(input.topicId());

        var sourceIds = new HashSet<String>();
        var words = new HashSet<String>();
        var deletedBySourceId = new HashMap<String, Long>();
        jdbc.query("SELECT id, word, word_atlas_id, deleted_at FROM vocabulary WHERE topic_id = ?", row -> {
            String sourceId = row.getString("word_atlas_id");
            if (row.getTimestamp("deleted_at") == null) {
                words.add(wordKey(row.getString("word")));
                if (sourceId != null) sourceIds.add(sourceId);
            } else if (sourceId != null) {
                deletedBySourceId.put(sourceId, row.getLong("id"));
            }
        }, input.topicId());

        var rows = new ArrayList<Row>();
        var inserts = new ArrayList<Object[]>();
        var restorations = new ArrayList<Object[]>();
        int duplicates = 0;
        int errors = 0;
        for (JsonNode node : input.entries()) {
            int number = rows.size() + 1;
            String word = "";
            try {
                word = required(field(node, "word"), 120, "Từ tiếng Anh");
                String sourceId = field(node, "sourceId");
                if (sourceId == null || !SOURCE_ID.matcher(sourceId).matches()) {
                    throw invalid("ID mục từ trong Word Atlas không hợp lệ.");
                }
                String key = wordKey(word);
                if (sourceIds.contains(sourceId) || words.contains(key)) {
                    rows.add(new Row(number, word, State.DUPLICATE, "Từ hoặc ID nguồn đã có trong chủ đề đích hoặc lô này."));
                    duplicates++;
                    continue;
                }
                var item = new WordInput(input.topicId(), word, field(node, "phonetic"), field(node, "meaningVi"),
                        field(node, "exampleEn"), field(node, "exampleVi"), null);
                Long deletedId = deletedBySourceId.get(sourceId);
                if (deletedId == null) {
                    inserts.add(new Object[]{input.topicId(), item.word(), item.phonetic(), item.meaningVi(),
                            item.exampleEn(), item.exampleVi(), sourceId, sourceCommit});
                    rows.add(new Row(number, word, State.NEW, null));
                } else {
                    restorations.add(new Object[]{item.word(), item.phonetic(), item.meaningVi(), item.exampleEn(),
                            item.exampleVi(), sourceCommit, deletedId});
                    rows.add(new Row(number, word, State.RESTORE, "Từ đã xoá sẽ được nhập lại và xuất bản."));
                }
                sourceIds.add(sourceId);
                words.add(key);
            } catch (ResponseStatusException failure) {
                rows.add(new Row(number, word, State.ERROR, failure.getReason()));
                errors++;
            }
        }

        if (save && !inserts.isEmpty()) {
            jdbc.batchUpdate("""
                    INSERT INTO vocabulary (topic_id, word, phonetic, meaning_vi, example_en, example_vi,
                                            word_atlas_id, word_atlas_commit, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED')
                    """, inserts);
        }
        if (save && !restorations.isEmpty()) {
            // Reuse the original ID so notebook and story references still point to the same word.
            jdbc.batchUpdate("""
                    UPDATE vocabulary
                    SET word = ?, phonetic = ?, meaning_vi = ?, example_en = ?, example_vi = ?,
                        word_atlas_commit = COALESCE(?, word_atlas_commit), status = 'PUBLISHED', deleted_at = NULL
                    WHERE id = ? AND deleted_at IS NOT NULL
                    """, restorations);
        }
        int imported = save ? inserts.size() + restorations.size() : 0;
        return new Result(inserts.size(), restorations.size(), duplicates, errors, imported, rows);
    }

    private static String field(JsonNode node, String name) {
        JsonNode value = node.path(name);
        if (value.isMissingNode() || value.isNull()) return null;
        if (!value.isString()) throw invalid("Trường " + name + " phải là văn bản.");
        return value.asString();
    }

    private static String wordKey(String word) {
        return Normalizer.normalize(word.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }
}
