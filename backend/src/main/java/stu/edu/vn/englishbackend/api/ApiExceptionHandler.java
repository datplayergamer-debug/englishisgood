package stu.edu.vn.englishbackend.api;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;
import stu.edu.vn.englishbackend.ai.AiFailure;
import stu.edu.vn.englishbackend.auth.AuthFailure;
import stu.edu.vn.englishbackend.quiz.QuizAttemptService;
import stu.edu.vn.englishbackend.story.StoryAttemptService;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(AiFailure.class)
    ResponseEntity<ApiError> ai(AiFailure ex) { return ex.response(); }

    @ExceptionHandler(AuthFailure.class)
    ResponseEntity<ApiError> auth(AuthFailure ex) { return ResponseEntity.status(ex.status).body(new ApiError(ex.code,ex.getMessage())); }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> invalid(Exception ex) { return ResponseEntity.unprocessableContent().body(new ApiError("VALIDATION_ERROR","Thông tin không hợp lệ. Vui lòng kiểm tra các trường đã nhập.")); }
    @ExceptionHandler({QuizAttemptService.Conflict.class, StoryAttemptService.Conflict.class})
    ResponseEntity<ApiError> attemptConflict() {
        return ResponseEntity.status(409).body(new ApiError("ATTEMPT_CONFLICT", "Mã lượt đã được dùng cho một bài nộp khác."));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> conflict(Exception ex) { return ResponseEntity.status(409).body(new ApiError("DATA_CONFLICT","Dữ liệu đã tồn tại hoặc xung đột. Vui lòng kiểm tra lại.")); }
    @ExceptionHandler({DataAccessException.class,org.springframework.transaction.CannotCreateTransactionException.class})
    ResponseEntity<ApiError> database(Exception ex) { return ResponseEntity.status(503).body(new ApiError("SERVICE_UNAVAILABLE","Cơ sở dữ liệu tạm thời không sẵn sàng.")); }
    @ExceptionHandler({org.springframework.web.servlet.resource.NoResourceFoundException.class,org.springframework.web.servlet.NoHandlerFoundException.class})
    ResponseEntity<ApiError> missing(Exception ex) {
        return ResponseEntity.status(404).body(new ApiError("NOT_FOUND","Không tìm thấy tài nguyên."));
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> status(ResponseStatusException ex) {
        if (ex.getStatusCode().value() == 404) return missing(ex);
        if (ex.getStatusCode().value() == 409) {
            return ResponseEntity.status(409).body(new ApiError("DATA_CONFLICT", ex.getReason()));
        }
        if (ex.getStatusCode().value() == 422) {
            return ResponseEntity.unprocessableContent().body(new ApiError("VALIDATION_ERROR", ex.getReason()));
        }
        return unexpected(ex);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Unexpected API failure type: {}",ex.getClass().getName());
        return ResponseEntity.internalServerError().body(new ApiError("INTERNAL_ERROR","Máy chủ gặp lỗi. Vui lòng thử lại."));
    }
}
