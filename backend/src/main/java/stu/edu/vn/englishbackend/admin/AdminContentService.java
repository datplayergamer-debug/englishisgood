package stu.edu.vn.englishbackend.admin;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static stu.edu.vn.englishbackend.admin.AdminDtos.*;

@Service
public class AdminContentService {
    private final AdminContentRepository content;

    public AdminContentService(AdminContentRepository content) {
        this.content = content;
    }

    public List<Topic> topics() {
        return content.topics();
    }

    public List<Word> words(Long topicId) {
        return content.words(topicId);
    }

    @Transactional
    public Topic createTopic(TopicInput input) {
        requireDraft(input.status());
        return content.insertTopic(input);
    }

    @Transactional
    public Topic updateTopic(long id, TopicInput input) {
        Status current = content.lockTopic(id);
        if (input.status() == Status.PUBLISHED && content.topic(id).publishedWordCount() == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hãy xuất bản ít nhất một từ vựng trước khi xuất bản chủ đề.");
        }
        return content.updateTopic(id, input, input.status() == null ? current : input.status());
    }

    @Transactional
    public Word createWord(WordInput input) {
        requireDraft(input.status());
        if (input.topicId() == null || input.topicId() <= 0) throw invalid("Hãy chọn chủ đề hợp lệ.");
        content.lockTopic(input.topicId());
        return content.insertWord(input);
    }

    @Transactional
    public Word updateWord(long id, WordInput input) {
        long topicId = content.word(id).topicId();
        content.lockTopic(topicId);
        if (input.topicId() != null && input.topicId() != topicId) {
            throw invalid("Từ vựng phải giữ nguyên chủ đề hiện tại.");
        }
        Status current = content.lockWord(id);
        return content.updateWord(id, input, input.status() == null ? current : input.status());
    }

    @Transactional
    public void deleteTopic(long id) {
        content.lockTopic(id);
        content.deleteTopic(id);
    }

    @Transactional
    public void deleteWord(long id) {
        content.lockTopic(content.word(id).topicId());
        content.lockWord(id);
        content.deleteWord(id);
    }

    private static void requireDraft(Status status) {
        if (status != null && status != Status.DRAFT) throw invalid("Nội dung mới phải ở trạng thái nháp.");
    }
}
