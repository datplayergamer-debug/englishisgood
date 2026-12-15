package stu.edu.vn.englishbackend.auth;

public class AuthFailure extends RuntimeException {
    public final int status;
    public final String code;
    public AuthFailure(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    public static AuthFailure unauthorized() {
        return new AuthFailure(401, "AUTH_REQUIRED", "Phiên không hợp lệ. Vui lòng đăng nhập lại.");
    }
}
