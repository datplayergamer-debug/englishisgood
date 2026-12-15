package stu.edu.vn.englishbackend.badges;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class BadgeController {
    private final BadgeService badges;

    public BadgeController(BadgeService badges) {
        this.badges = badges;
    }

    @PostMapping("/api/v1/me/badges/snapshot")
    public List<BadgeService.Badge> snapshot(@AuthenticationPrincipal Jwt jwt) {
        return badges.refresh(Long.parseLong(jwt.getSubject()));
    }
}
