package stu.edu.vn.englishbackend.health;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import stu.edu.vn.englishbackend.api.ApiError;

@RestController
public class HealthController {
    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Operation(summary = "Kiểm tra Backend và kết nối MySQL")
    @ApiResponse(responseCode = "503", description = "MySQL không sẵn sàng")
    @GetMapping("/api/v1/health")
    public ResponseEntity<?> health() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(new Health("UP"));
        } catch (DataAccessException ex) {
            return ResponseEntity.status(503).body(new ApiError(
                    "SERVICE_UNAVAILABLE", "Cơ sở dữ liệu tạm thời không sẵn sàng."));
        }
    }

    public record Health(String status) {}
}
