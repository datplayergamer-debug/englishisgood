package stu.edu.vn.englishbackend.ai;

import org.springframework.http.ResponseEntity;
import stu.edu.vn.englishbackend.api.ApiError;

public final class AiFailure extends RuntimeException {
    private final int status;
    private final String code;
    private final Long retryAfter;

    AiFailure(int status, String code, String message) {
        this(status, code, message, null);
    }

    AiFailure(int status, String code, String message, Long retryAfter) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfter = retryAfter;
    }

    static AiFailure invalidInput(String message) {
        return new AiFailure(422, "AI_INVALID_INPUT", message);
    }

    static AiFailure invalidResponse() {
        return new AiFailure(502, "AI_INVALID_PROVIDER_RESPONSE", "Phản hồi AI không hợp lệ. Vui lòng thử lại.");
    }

    static AiFailure unavailable() {
        return new AiFailure(503, "AI_PROVIDER_UNAVAILABLE", "AI tạm gián đoạn. Vui lòng thử lại sau.");
    }

    static AiFailure providerAuth() {
        return new AiFailure(503, "AI_PROVIDER_AUTH", "AI chưa kết nối được với dịch vụ. Vui lòng báo quản trị viên.");
    }

    public ResponseEntity<ApiError> response() {
        var response = ResponseEntity.status(status);
        if (retryAfter != null) {
            response.header("Retry-After", retryAfter.toString());
        }
        return response.body(new ApiError(code, getMessage()));
    }
}
