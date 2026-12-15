package stu.edu.vn.englishbackend.user;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 255)
    private String email;
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;
    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;
    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;
    @Column(nullable = false, length = 10)
    private String role;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "token_version", nullable = false)
    private long tokenVersion;

    protected User() {}

    public User(String email, String passwordHash, String displayName, String role) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public String getAvatarUrl() { return avatarUrl; }
    public long getTokenVersion() { return tokenVersion; }
    public void rename(String name) { displayName = name; }
    public void setAvatarUrl(String url) { avatarUrl = url; }
    public void changePassword(String hash) { passwordHash = hash; }
    public void revokeSessions() { tokenVersion++; }
    public String getRole() { return role; }
}
