package stu.edu.vn.englishbackend.admin;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class AdminDtos {
    private AdminDtos() {}

    public enum Status {
        DRAFT, PUBLISHED, HIDDEN;

        @JsonCreator
        public static Status fromJson(String value) {
            return Status.valueOf(value);
        }
    }

    public record Topic(long id, String name, String description, Status status, long publishedWordCount) {}
    public record Word(long id, long topicId, String word, String phonetic, String meaningVi,
                       String exampleEn, String exampleVi, Status status) {}

    public record TopicInput(String name, String description, Status status) {
        public TopicInput {
            name = required(name, 150, "Tên chủ đề");
            description = text(description, false, "Mô tả");
        }
    }

    public record WordInput(Long topicId, String word, String phonetic, String meaningVi,
                            String exampleEn, String exampleVi, Status status) {
        public WordInput {
            word = required(word, 120, "Từ tiếng Anh");
            phonetic = required(phonetic, 120, "Phiên âm");
            meaningVi = required(meaningVi, 500, "Nghĩa tiếng Việt");
            exampleEn = text(exampleEn, true, "Ví dụ tiếng Anh");
            exampleVi = text(exampleVi, false, "Bản dịch ví dụ");
        }
    }

    static String required(String value, int max, String label) {
        if (value == null || value.isBlank()) throw invalid(label + " là trường bắt buộc.");
        String clean = value.strip();
        if (clean.codePointCount(0, clean.length()) > max) {
            throw invalid(label + " được nhập tối đa " + max + " ký tự.");
        }
        return clean;
    }

    static String text(String value, boolean required, String label) {
        if (value == null || value.isBlank()) {
            if (required) throw invalid(label + " là trường bắt buộc.");
            return null;
        }
        String clean = value.strip();
        if (clean.getBytes(StandardCharsets.UTF_8).length > 65_535) throw invalid(label + " quá dài.");
        return clean;
    }

    static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }
}
