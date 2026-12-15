package stu.edu.vn.improveyoureng.data.model;
public final class AuthSession {
    public final String accessToken, refreshToken;
    public final long expiresAt, refreshExpiresAt;
    public final UserProfile user;
    public AuthSession(String accessToken,long expiresAt,String refreshToken,long refreshExpiresAt,UserProfile user) {
        if(accessToken==null || accessToken.isEmpty() || refreshToken==null || !refreshToken.matches("[A-Za-z0-9_-]{43}") || expiresAt<=0 || refreshExpiresAt<=0 || user==null)
            throw new IllegalArgumentException("Phiên không hợp lệ");
        this.accessToken=accessToken;this.expiresAt=expiresAt;this.refreshToken=refreshToken;this.refreshExpiresAt=refreshExpiresAt;this.user=user;
    }
}
