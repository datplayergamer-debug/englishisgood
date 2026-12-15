package stu.edu.vn.englishbackend.leaderboard;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class WeeklyLeaderboardController {
    private final WeeklyLeaderboardService leaderboard;

    public WeeklyLeaderboardController(WeeklyLeaderboardService leaderboard) {
        this.leaderboard = leaderboard;
    }

    @GetMapping("/api/v1/me/weekly-leaderboard")
    public WeeklyLeaderboardService.Week current(@AuthenticationPrincipal Jwt jwt) {
        return leaderboard.current(Long.parseLong(jwt.getSubject()));
    }
}
