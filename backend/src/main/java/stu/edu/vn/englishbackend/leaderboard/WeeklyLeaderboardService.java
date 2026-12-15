package stu.edu.vn.englishbackend.leaderboard;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class WeeklyLeaderboardService {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public WeeklyLeaderboardService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Week current(long owner) {
        LocalDate start = LocalDate.ofInstant(clock.instant(), VIETNAM)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate end = start.plusWeeks(1);
        var rows = jdbc.query("""
                WITH earned AS (
                    SELECT p.user_id, SUM(p.delta) AS points
                    FROM point_transactions p
                    JOIN users u ON u.id = p.user_id
                    WHERE p.created_at >= ? AND p.created_at < ?
                      AND p.delta > 0 AND p.reason IN ('TASK_COMPLETED', 'PLAN_COMPLETED', 'EXTRA_STUDY')
                      AND u.role = 'USER'
                    GROUP BY p.user_id
                ), ranked AS (
                    SELECT user_id, points, RANK() OVER (ORDER BY points DESC) AS place,
                           ROW_NUMBER() OVER (ORDER BY points DESC, user_id) AS row_number_in_board
                    FROM earned
                )
                SELECT r.user_id, u.display_name, r.points, r.place, r.row_number_in_board
                FROM ranked r JOIN users u ON u.id = r.user_id
                WHERE r.row_number_in_board <= 20 OR r.user_id = ?
                ORDER BY r.row_number_in_board
                """, (rs, n) -> new RankedRow(rs.getLong("user_id"), rs.getInt("row_number_in_board") <= 20,
                        new Entry(rs.getString("display_name"), rs.getLong("points"), rs.getLong("place"))),
                utcStart(start), utcStart(end), owner);

        var entries = rows.stream().filter(RankedRow::inTop).map(RankedRow::entry).toList();
        var me = rows.stream().filter(row -> row.userId() == owner).map(RankedRow::entry)
                .map(entry -> new Standing(entry.points(), entry.rank())).findFirst().orElse(new Standing(0, null));
        return new Week(start, end, entries, me);
    }

    private static LocalDateTime utcStart(LocalDate date) {
        return LocalDateTime.ofInstant(date.atStartOfDay(VIETNAM).toInstant(), ZoneOffset.UTC);
    }

    private record RankedRow(long userId, boolean inTop, Entry entry) {}
    public record Entry(String displayName, long points, long rank) {}
    public record Standing(long points, Long rank) {}
    public record Week(LocalDate weekStart, LocalDate weekEndExclusive, List<Entry> entries, Standing me) {}
}
