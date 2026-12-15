package stu.edu.vn.englishbackend.settings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class LearningSettings {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public LearningSettings(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public record Level(@Min(1) @Max(180) int minutes, @NotNull @Min(0) @Max(10000) Integer completionBonus,
                        @NotNull @Min(0) @Max(10000) Integer extraCap) {}

    public record Daily(@Min(1) @Max(1000) int taskPoints, @Valid @NotNull Level easy,
                        @Valid @NotNull Level medium, @Valid @NotNull Level hard) {
        public List<Level> levels() { return List.of(easy, medium, hard); }
    }

    public record Badges(@NotNull Boolean streak7, @NotNull Boolean streak30,
                         @NotNull Boolean days100, @NotNull Boolean hardPlan) {}

    public record Item(@NotNull Boolean available, @Min(1) @Max(10000) int price,
                       @Min(1) @Max(99) int capacity) {}

    public record Settings(@Valid @NotNull Daily daily, @Valid @NotNull Badges badges, @Valid @NotNull Item item) {}
    public record Revision(@NotNull @PositiveOrZero Integer revision, @Valid @NotNull Settings settings) {}

    public static Daily originalDaily() {
        return new Daily(10, new Level(10, 5, 17), new Level(20, 30, 40), new Level(30, 70, 75));
    }

    public Revision current() {
        return jdbc.queryForObject("SELECT revision, settings FROM learning_settings WHERE id=1",
                (row, index) -> {
                    String stored = row.getString("settings");
                    Settings settings = stored == null
                            ? new Settings(originalDaily(), new Badges(true, true, true, true), new Item(true, 100, 2))
                            : json.readValue(stored, Settings.class);
                    return new Revision(row.getInt("revision"), settings);
                });
    }

    public Revision save(Revision input) {
        var daily = input.settings().daily();
        if (!increasing(daily.easy(), daily.medium()) || !increasing(daily.medium(), daily.hard())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Thời lượng, thưởng hoàn thành và trần điểm học thêm phải tăng hoặc giữ nguyên khi lên mức cao hơn.");
        }
        int updated = jdbc.update("""
                UPDATE learning_settings SET revision=revision+1, settings=? WHERE id=1 AND revision=?
                """, json.writeValueAsString(input.settings()), input.revision());
        if (updated == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Cấu hình đã được thay đổi. Hãy tải lại trước khi lưu.");
        return new Revision(input.revision() + 1, input.settings());
    }

    private static boolean increasing(Level earlier, Level later) {
        return later.minutes() >= earlier.minutes() && later.completionBonus() >= earlier.completionBonus()
                && later.extraCap() >= earlier.extraCap();
    }
}
