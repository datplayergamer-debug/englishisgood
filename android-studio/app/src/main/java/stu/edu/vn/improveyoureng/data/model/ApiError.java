package stu.edu.vn.improveyoureng.data.model;

public final class ApiError {
    public final String code;
    public final String message;
    public final int retryAfterSeconds;

    public ApiError(String code, String message) {
        this(code, message, 0);
    }

    public ApiError(String code, String message, int retryAfterSeconds) {
        if (code == null || code.trim().isEmpty() || message == null || message.trim().isEmpty()) {
            throw new IllegalArgumentException("Lỗi cần có code và message");
        }
        this.code = code;
        this.message = message;
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
