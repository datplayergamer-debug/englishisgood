package stu.edu.vn.englishbackend.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static stu.edu.vn.englishbackend.auth.AuthDtos.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final AuthService service;
    private final AuthThrottle throttle;
    public AuthController(AuthService service,AuthThrottle throttle) { this.service=service;this.throttle=throttle; }
    @PostMapping("/auth/register")
    public ResponseEntity<Message> register(@Valid @RequestBody Register input,HttpServletRequest request) {
        throttle.check("register:"+request.getRemoteAddr(),20);
        service.register(input);
        return ResponseEntity.status(201).body(new Message("Đăng ký thành công. Vui lòng đăng nhập."));
    }
    @PostMapping("/auth/login")
    public Session login(@Valid @RequestBody Login input,HttpServletRequest request) {
        throttle.check("login-ip:"+request.getRemoteAddr(),60);
        throttle.check("login:"+request.getRemoteAddr()+":"+input.email(),10);
        return service.login(input);
    }
    @PostMapping("/auth/refresh")
    public Session refresh(@Valid @RequestBody Refresh input,HttpServletRequest request) {
        throttle.check("refresh:"+request.getRemoteAddr(),120);
        return service.refresh(input.refreshToken());
    }
    @io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
    @GetMapping("/me") public Profile me(@AuthenticationPrincipal Jwt jwt) { return service.me(id(jwt)); }
    @io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
    @PatchMapping("/me") public Profile updateProfile(@AuthenticationPrincipal Jwt jwt,
                                                      @Valid @RequestBody ProfileUpdate input) {
        return service.updateProfile(id(jwt), input);
    }
    @io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
    @GetMapping("/me/avatar") public ResponseEntity<Avatar> avatar(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(service.avatar(id(jwt)));
    }
    @io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
    @PatchMapping("/me/password")
    public ResponseEntity<Void> password(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Password input) {
        service.password(id(jwt),input);return ResponseEntity.noContent().build();
    }
    @io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
    @PostMapping("/auth/logout") public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt) {
        service.logout(id(jwt));return ResponseEntity.noContent().build();
    }
    private long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
}
