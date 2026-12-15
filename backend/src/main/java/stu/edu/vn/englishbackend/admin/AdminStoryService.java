package stu.edu.vn.englishbackend.admin;

import java.nio.charset.StandardCharsets;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import static stu.edu.vn.englishbackend.admin.AdminStoryRepository.StoredKeyword;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminStoryService {
    private static final Pattern MARKER = Pattern.compile("\\{\\{([1-9][0-9]*)}}");
    public record StorySummary(long id, long topicId, String topicName, String title, String status,
                               Long replacesStoryId, boolean everPublished, boolean superseded) {}
    public record StoryDetail(StorySummary story, String content, String translationVi, List<KeywordInput> keywords) {}
    public record KeywordInput(int start, int end, long vocabularyId) {}
    public record StoryInput(long topicId, String title, String content, String translationVi, List<KeywordInput> keywords) {}
    public record Preview(String title, String content, String translationVi, int sentenceCount, String template, List<String> answers,
                          List<String> wordBank) {}

    private record Prepared(String title, int sentenceCount, String template, String translationVi, List<StoredKeyword> keywords) {}
    private final JdbcTemplate jdbc;
    private final AdminContentRepository contentRepository;
    private final AdminStoryRepository stories;

    AdminStoryService(JdbcTemplate jdbc, AdminContentRepository contentRepository, AdminStoryRepository stories) {
        this.jdbc = jdbc;
        this.contentRepository = contentRepository;
        this.stories = stories;
    }

    public List<StorySummary> list() {
        return stories.list();
    }

    @Transactional(readOnly = true)
    public StoryDetail detail(long id) {
        var stored = stories.story(id);
        var markers = MARKER.matcher(stored.template());
        var content = new StringBuilder();
        var keywords = new ArrayList<KeywordInput>();
        int cursor = 0;
        for (var keyword : stories.keywords(id)) {
            if (!markers.find() || !markers.group(1).equals(Integer.toString(keyword.number()))) {
                throw conflict("Vị trí từ khóa của truyện đã lưu không hợp lệ.");
            }
            content.append(stored.template(), cursor, markers.start());
            int start = content.length();
            content.append(keyword.answer());
            keywords.add(new KeywordInput(start, content.length(), keyword.vocabularyId()));
            cursor = markers.end();
        }
        if (markers.find()) throw conflict("Truyện đã lưu thiếu từ khóa.");
        content.append(stored.template(), cursor, stored.template().length());
        return new StoryDetail(stored.summary(), content.toString(), stored.translationVi(), keywords);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StoryDetail create(StoryInput input) {
        return create(input, false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StoryDetail createGenerated(StoryInput input) {
        return create(input, true);
    }

    private StoryDetail create(StoryInput input, boolean generated) {
        contentRepository.lockTopic(input.topicId());
        var story = prepare(input, generated);
        if (generated) requireVisibleWords(input.topicId(), story.keywords());
        long id = stories.insert(input.topicId(), null, story.title(), story.template(), story.translationVi(), story.sentenceCount());
        stories.replaceKeywords(id, input.topicId(), story.keywords());
        return detail(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StoryDetail save(long id, StoryInput input) {
        var existing = lockTopicAndRead(id);
        requireEditable(existing, input);
        savePrepared(existing, prepare(input, false));
        return detail(id);
    }

    private static void requireEditable(StorySummary existing, StoryInput input) {
        if (existing.everPublished()) throw conflict("Hãy tạo bản nháp mới để sửa truyện đã xuất bản.");
        if (existing.topicId() != input.topicId()) throw invalid("Không thể đổi chủ đề của bản nháp đã lưu.");
    }

    private void savePrepared(StorySummary existing, Prepared story) {
        stories.save(existing.id(), story.title(), story.template(), story.translationVi(), story.sentenceCount());
        stories.replaceKeywords(existing.id(), existing.topicId(), story.keywords());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long id) {
        if (lockTopicAndRead(id).everPublished()) {
            stories.deletePublished(id);
        } else {
            stories.deleteDraft(id);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StoryDetail draft(long id) {
        var existing = lockTopicAndRead(id);
        if (!existing.everPublished()) throw conflict("Truyện này chưa từng xuất bản.");
        requireCurrent(existing);
        Long successor = stories.successor(id);
        if (successor != null) return detail(successor);
        var source = detail(id);
        var copy = prepare(new StoryInput(existing.topicId(), existing.title(), source.content(), source.translationVi(), source.keywords()), false);
        long draftId = stories.insert(existing.topicId(), id, copy.title(), copy.template(), copy.translationVi(), copy.sentenceCount());
        stories.replaceKeywords(draftId, existing.topicId(), copy.keywords());
        return detail(draftId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StorySummary publish(long id, StoryInput input) {
        var existing = lockTopicAndRead(id);
        requireCurrent(existing);
        StoryInput candidate = input;
        if (candidate == null) {
            var story = detail(id);
            candidate = new StoryInput(existing.topicId(), existing.title(), story.content(), story.translationVi(), story.keywords());
        } else {
            requireEditable(existing, candidate);
        }
        var checked = prepare(candidate, true);
        requireVisibleWords(existing.topicId(), checked.keywords());
        if (input != null) savePrepared(existing, checked);
        if (existing.replacesStoryId() != null) stories.hide(existing.replacesStoryId());
        stories.publish(id, checked.sentenceCount());
        return stories.story(id).summary();
    }

    private void requireVisibleWords(long topicId, List<StoredKeyword> keywords) {
        if (contentRepository.topic(topicId).status() != AdminDtos.Status.PUBLISHED) {
            throw invalid("Cần xuất bản chủ đề trước khi xuất bản truyện.");
        }
        var visibleWords = new HashSet<>(jdbc.queryForList(
                "SELECT id FROM vocabulary WHERE topic_id = ? AND status = 'PUBLISHED'", Long.class, topicId));
        if (keywords.stream().anyMatch(key -> !visibleWords.contains(key.vocabularyId()))) {
            throw invalid("Mỗi từ vựng liên kết phải được xuất bản trước khi xuất bản truyện.");
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StorySummary hide(long id) {
        var existing = lockTopicAndRead(id);
        if (!existing.everPublished()) throw conflict("Chỉ có thể ẩn truyện đã từng xuất bản.");
        stories.hide(id);
        return stories.story(id).summary();
    }

    private StorySummary lockTopicAndRead(long id) {
        contentRepository.lockTopic(stories.story(id).summary().topicId());
        return stories.story(id).summary();
    }

    private static void requireCurrent(StorySummary story) {
        if (story.superseded()) throw conflict("Truyện này đã được thay bằng phiên bản mới.");
    }

    public Preview preview(StoryInput input) {
        var prepared = prepare(input, true);
        var answers = prepared.keywords().stream().map(StoredKeyword::answer).toList();
        var wordBank = new ArrayList<>(answers);
        Collections.shuffle(wordBank);
        return new Preview(prepared.title(), input.content(), prepared.translationVi(), prepared.sentenceCount(), prepared.template(), answers, wordBank);
    }

    private Prepared prepare(StoryInput input, boolean complete) {
        if (input.title() == null || input.title().isBlank() || input.title().strip().length() > 200) {
            throw invalid("Nhập tiêu đề từ 1 đến 200 ký tự.");
        }
        String content = input.content();
        if (content == null || content.getBytes(StandardCharsets.UTF_8).length > 65_535) {
            throw invalid("Nội dung truyện đang trống hoặc vượt giới hạn lưu trữ.");
        }
        if (content.contains("{{") || content.contains("}}")) {
            throw invalid("Nội dung truyện không được chứa ký hiệu {{ hoặc }}.");
        }
        String translation = input.translationVi() == null ? null : input.translationVi().strip();
        if (translation != null && translation.getBytes(StandardCharsets.UTF_8).length > 65_535) {
            throw invalid("Bản dịch vượt giới hạn lưu trữ.");
        }
        int sentences = countSentences(content);
        if (complete && (sentences < 10 || sentences > 15)) {
            throw invalid("Truyện cần 10–15 câu. Hiện có " + sentences + " câu.");
        }
        if (complete && (input.keywords() == null || input.keywords().size() < 5)) {
            throw invalid("Truyện cần ít nhất 5 vị trí từ khóa.");
        }
        if (input.topicId() <= 0 || !Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM topics WHERE id = ? AND deleted_at IS NULL)", Boolean.class, input.topicId()))) {
            throw invalid("Chọn một chủ đề có trong danh sách.");
        }
        var submittedKeywords = input.keywords() == null ? List.<KeywordInput>of() : input.keywords();
        if (submittedKeywords.stream().anyMatch(keyword -> keyword == null)) {
            throw invalid("Có vị trí từ khóa bị thiếu.");
        }

        var vocabularyIds = new HashSet<>(jdbc.queryForList(
                "SELECT id FROM vocabulary WHERE topic_id = ?", Long.class, input.topicId()));
        var keywords = submittedKeywords.stream().sorted(Comparator.comparingInt(KeywordInput::start)).toList();
        var template = new StringBuilder();
        var storedKeywords = new ArrayList<StoredKeyword>();
        int cursor = 0;
        for (KeywordInput keyword : keywords) {
            if (keyword.start() < cursor || keyword.end() <= keyword.start() || keyword.end() > content.length()
                    || splitsSurrogate(content, keyword.start()) || splitsSurrogate(content, keyword.end())) {
                throw invalid("Các vị trí từ khóa phải nằm trong truyện và không được chồng lên nhau.");
            }
            String answer = content.substring(keyword.start(), keyword.end());
            if (answer.length() > 120 || !answer.equals(answer.strip()) || answer.lines().count() != 1
                    || answer.codePoints().noneMatch(Character::isLetterOrDigit)) {
                throw invalid("Mỗi dạng từ cần nằm trên một dòng, có chữ hoặc số và dài tối đa 120 ký tự.");
            }
            if (!vocabularyIds.contains(keyword.vocabularyId())) {
                throw invalid("Mỗi vị trí từ khóa phải liên kết với từ vựng thuộc chủ đề đã chọn.");
            }
            int number = storedKeywords.size() + 1;
            storedKeywords.add(new StoredKeyword(number, keyword.vocabularyId(), answer));
            template.append(content, cursor, keyword.start()).append("{{").append(number).append("}}");
            cursor = keyword.end();
        }
        template.append(content, cursor, content.length());
        String marked = template.toString();
        if (marked.getBytes(StandardCharsets.UTF_8).length > 65_535) {
            throw invalid("Nội dung sau khi đánh dấu vượt giới hạn lưu trữ.");
        }
        String unmarked = MARKER.matcher(marked).replaceAll("");
        if (unmarked.contains("{{") || unmarked.contains("}}")) {
            throw invalid("Vị trí từ khóa nằm giữa các dấu ngoặc dùng để đánh dấu ô trống.");
        }
        return new Prepared(input.title().strip(), sentences, marked, translation, storedKeywords);
    }

    private static int countSentences(String text) {
        BreakIterator boundaries = BreakIterator.getSentenceInstance(Locale.ENGLISH);
        boundaries.setText(text);
        int count = 0;
        for (int start = boundaries.first(), end = boundaries.next(); end != BreakIterator.DONE;
                start = end, end = boundaries.next()) {
            if (text.substring(start, end).codePoints().anyMatch(Character::isLetterOrDigit)) count++;
        }
        return count;
    }

    private static boolean splitsSurrogate(String text, int offset) {
        return offset > 0 && offset < text.length() && Character.isSurrogatePair(text.charAt(offset - 1), text.charAt(offset));
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }
}
