package stu.edu.vn.englishbackend.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService resets;
    private final PasswordResetMail mail;
    private final AuthThrottle throttle;

    public PasswordResetController(PasswordResetService resets, PasswordResetMail mail, AuthThrottle throttle) {
        this.resets = resets;
        this.mail = mail;
        this.throttle = throttle;
    }

    @PostMapping("/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AuthDtos.Message request(@Valid @RequestBody Address input, HttpServletRequest request) {
        throttle.check("reset-request:" + request.getRemoteAddr(), 10);
        mail.request(input.email());
        return new AuthDtos.Message("Nếu email thuộc tài khoản học viên, mã xác minh sẽ được gửi.");
    }

    @PostMapping("/verify")
    public Verified verify(@Valid @RequestBody Verify input, HttpServletRequest request) {
        throttle.check("reset-verify:" + request.getRemoteAddr(), 30);
        return new Verified(resets.verify(input.email(), input.code()));
    }

    @PostMapping("/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void complete(@Valid @RequestBody Complete input, HttpServletRequest request) {
        throttle.check("reset-complete:" + request.getRemoteAddr(), 10);
        resets.complete(input.email(), input.resetToken(), input.password());
    }

    public record Address(@NotBlank @Email @Size(max=255) String email) {
        public Address { email = AuthDtos.email(email); }
    }
    public record Verify(@NotBlank @Email @Size(max=255) String email,
                         @NotNull @Pattern(regexp="[0-9]{6}") String code) {
        public Verify { email = AuthDtos.email(email); }
    }
    public record Complete(@NotBlank @Email @Size(max=255) String email,
                           @NotNull @Pattern(regexp="[A-Za-z0-9_-]{43}") String resetToken,
                           @NotBlank @Size(min=12,max=72) String password) {
        public Complete { email = AuthDtos.email(email); }
    }
    public record Verified(String resetToken) {}
}
