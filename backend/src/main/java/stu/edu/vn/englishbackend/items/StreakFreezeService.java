package stu.edu.vn.englishbackend.items;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StreakFreezeService {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate jdbc;

    public StreakFreezeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Runs under the same account lock as plan completions and purchases.
    public int previousStreak(long owner, LocalDate before) {
        var completed = jdbc.query("""
                SELECT plan_date, streak_count FROM daily_plans
                WHERE user_id=? AND plan_date<? AND completed_at IS NOT NULL
                ORDER BY plan_date DESC LIMIT 1
                """, (row, index) -> new CompletedDay(row.getObject("plan_date", LocalDate.class),
                row.getInt("streak_count")), owner, before).stream().findFirst().orElse(null);
        if (completed == null) return 0;

        var unused = available(owner);
        var protectedDays = jdbc.query("""
                SELECT protected_date FROM streak_freeze_uses
                WHERE user_id=? AND protected_date>? AND protected_date<?
                ORDER BY protected_date
                """, (row, index) -> row.getObject(1, LocalDate.class), owner, completed.date(), before);
        int covered = 0;
        int spent = 0;
        for (LocalDate day = completed.date().plusDays(1); day.isBefore(before); day = day.plusDays(1)) {
            if (covered < protectedDays.size() && day.equals(protectedDays.get(covered))) {
                covered++;
                continue;
            }
            if (spent == unused.size() || !unused.get(spent).purchasedAt().isBefore(utc(day.plusDays(1)))) {
                return 0;
            }
            jdbc.update("INSERT INTO streak_freeze_uses(user_id,protected_date,purchase_id) VALUES (?,?,?)",
                    owner, day, unused.get(spent).id());
            spent++;
        }
        return completed.streak();
    }

    public void settleClosedDays(long owner, Instant now) {
        // A heartbeat can still finish yesterday for up to 30 seconds after midnight.
        previousStreak(owner, now.minusSeconds(30).atZone(VIETNAM).toLocalDate());
    }

    int quantity(long owner) {
        return available(owner).size();
    }

    private List<UnusedCard> available(long owner) {
        return jdbc.query("""
                SELECT p.id,p.created_at FROM point_transactions p
                LEFT JOIN streak_freeze_uses f ON f.purchase_id=p.id
                WHERE p.user_id=? AND p.reason='ITEM_PURCHASE' AND p.source_type='STREAK_FREEZE'
                  AND f.purchase_id IS NULL
                ORDER BY p.created_at,p.id
                """, (row, index) -> new UnusedCard(row.getLong("id"),
                row.getObject("created_at", LocalDateTime.class)), owner);
    }

    private static LocalDateTime utc(LocalDate date) {
        return date.atStartOfDay(VIETNAM).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private record CompletedDay(LocalDate date, int streak) {}
    private record UnusedCard(long id, LocalDateTime purchasedAt) {}
}
