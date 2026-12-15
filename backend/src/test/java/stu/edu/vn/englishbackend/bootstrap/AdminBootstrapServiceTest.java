package stu.edu.vn.englishbackend.bootstrap;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import stu.edu.vn.englishbackend.user.User;
import stu.edu.vn.englishbackend.user.UserRepository;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapServiceTest {
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final String PASSWORD = "a-test-password-123";
    private UserRepository users;
    private AdminBootstrapService service;

    @BeforeEach
    void setup() {
        users = mock(UserRepository.class);
        service = new AdminBootstrapService(users, VALIDATORS.getValidator());
    }

    @AfterAll
    static void closeValidator() { VALIDATORS.close(); }

    @Test
    void normalizesEmailAndStoresOnlyBcrypt() {
        when(users.findByEmail("admin@example.test")).thenReturn(Optional.empty());
        assertThat(service.create(" Admin@Example.Test ", PASSWORD)).isTrue();
        var saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@example.test");
        assertThat(saved.getValue().getRole()).isEqualTo("ADMIN");
        assertThat(new BCryptPasswordEncoder().matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void existingAdminIsUnchanged() {
        when(users.findByEmail("admin@example.test")).thenReturn(Optional.of(
                new User("admin@example.test", "old hash", "Admin", "ADMIN")));
        assertThat(service.create("admin@example.test", PASSWORD)).isFalse();
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void neverPromotesExistingUser() {
        when(users.findByEmail("user@example.test")).thenReturn(Optional.of(
                new User("user@example.test", "old hash", "User", "USER")));
        assertThatThrownBy(() -> service.create("user@example.test", PASSWORD))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("từ chối nâng quyền");
        verify(users, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "invalid-email", "user@", "a b@example.test"})
    void rejectsInvalidEmail(String email) {
        assertThatThrownBy(() -> service.create(email, PASSWORD)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(users);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "            "})
    void rejectsMissingOrWeakPassword(String password) {
        assertThatThrownBy(() -> service.create("admin@example.test", password))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(users);
    }

    @Test
    void rejectsBcryptUtf8Truncation() {
        assertThatThrownBy(() -> service.create("admin@example.test", "ấ".repeat(25)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(users);
    }
}
