package stu.edu.vn.englishbackend.bootstrap;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import stu.edu.vn.englishbackend.user.User;
import stu.edu.vn.englishbackend.user.UserRepository;

@Service
@Profile("bootstrap")
public class AdminBootstrapService {
    private final UserRepository users;
    private final Validator validator;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    public AdminBootstrapService(UserRepository users, Validator validator) {
        this.users = users;
        this.validator = validator;
    }

    @Transactional
    public boolean create(String email, String password) {
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (!validator.validate(new Input(normalized, password)).isEmpty()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Email hoặc mật khẩu Admin không hợp lệ (12 ký tự, tối đa 72 byte UTF-8).");
        }
        var existing = users.findByEmail(normalized);
        if (existing.isPresent()) {
            if (!"ADMIN".equals(existing.get().getRole())) {
                throw new IllegalStateException("Email thuộc tài khoản USER; từ chối nâng quyền.");
            }
            return false;
        }
        users.saveAndFlush(new User(normalized, encoder.encode(password), "Quản trị viên", "ADMIN"));
        return true;
    }

    private record Input(@NotBlank @Email @Size(max = 255) String email,
                         @NotBlank @Size(min = 12, max = 72) String password) {}
}
