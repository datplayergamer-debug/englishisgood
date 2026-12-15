package stu.edu.vn.englishbackend.auth;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.Locale;
import stu.edu.vn.englishbackend.user.User;

public final class AuthDtos {
    private AuthDtos() {}
    public static String email(String value) { return value == null ? "" : value.strip().toLowerCase(Locale.ROOT); }
    public record Register(@NotBlank @Size(max=100) String displayName,
                           @NotBlank @Email @Size(max=255) String email,
                           @NotBlank @Size(min=12, max=72) String password) {
        public Register { email = AuthDtos.email(email); displayName = displayName == null ? "" : displayName.strip(); }
    }
    public record Login(@NotBlank @Email @Size(max=255) String email, @NotBlank @Size(max=72) String password) {
        public Login { email = AuthDtos.email(email); }
    }
    public record Refresh(@NotNull @Pattern(regexp="[A-Za-z0-9_-]{43}") String refreshToken) {}
    public record ProfileUpdate(@NotBlank @Size(max=100) String displayName,
                                @Size(max=AvatarImage.MAX_ENCODED_LENGTH) String avatarJpeg) {
        public ProfileUpdate { displayName = displayName == null ? "" : displayName.strip(); }
    }
    public record Avatar(String jpeg) {}
    public record Password(@NotBlank @Size(max=72) String currentPassword,
                           @NotBlank @Size(min=12,max=72) String newPassword) {}
    public record Profile(long id, String email, String displayName, String avatarUrl, String role) {
        public static Profile of(User user) {
            return new Profile(user.getId(), user.getEmail(), user.getDisplayName(), user.getAvatarUrl(), user.getRole());
        }
    }
    public record Session(String accessToken, String tokenType, Instant expiresAt,
                          String refreshToken, Instant refreshExpiresAt, Profile user) {}
    public record Message(String message) {}
}
