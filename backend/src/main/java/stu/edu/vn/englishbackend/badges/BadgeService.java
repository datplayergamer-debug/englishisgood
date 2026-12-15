package stu.edu.vn.englishbackend.badges;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import stu.edu.vn.englishbackend.daily.DailyPlanService;
import stu.edu.vn.englishbackend.settings.LearningSettings;

@Service
public class BadgeService {
    public enum Code { STREAK_7, STREAK_30, DAYS_100, HARD_PLAN }

    private final JdbcTemplate jdbc;
    private final DailyPlanService plans;
    private final Clock clock;
    private final LearningSettings settings;

    public BadgeService(JdbcTemplate jdbc, DailyPlanService plans, Clock clock, LearningSettings settings) {
        this.jdbc = jdbc;
        this.plans = plans;
        this.clock = clock;
        this.settings = settings;
    }

    @Transactional
    public List<Badge> refresh(long owner) {
        plans.lockOwner(owner);
        var earned = jdbc.query("""
                SELECT badge_code, earned_at FROM user_badges WHERE user_id=?
                """, rs -> {
            var stamps = new EnumMap<Code, Instant>(Code.class);
            while (rs.next()) {
                stamps.put(Code.valueOf(rs.getString("badge_code")),
                        rs.getObject("earned_at", LocalDateTime.class).toInstant(ZoneOffset.UTC));
            }
            return stamps;
        }, owner);
        var rules = settings.current().settings().badges();
        var enabled = new EnumMap<Code, Boolean>(Code.class);
        enabled.put(Code.STREAK_7, rules.streak7());
        enabled.put(Code.STREAK_30, rules.streak30());
        enabled.put(Code.DAYS_100, rules.days100());
        enabled.put(Code.HARD_PLAN, rules.hardPlan());
        if (earned.size() != Code.values().length) {
            // A completed day keeps its streak count even if the learner upgrades that day's plan.
            var totals = jdbc.queryForObject("""
                    SELECT COUNT(*) AS days, COALESCE(MAX(streak_count),0) AS best
                    FROM daily_plans WHERE user_id=? AND streak_count>0
                    """, (row, index) -> new Totals(row.getLong("days"), row.getInt("best")), owner);
            grant(owner, earned, Code.STREAK_7, enabled.get(Code.STREAK_7) && totals.best() >= 7);
            grant(owner, earned, Code.STREAK_30, enabled.get(Code.STREAK_30) && totals.best() >= 30);
            grant(owner, earned, Code.DAYS_100, enabled.get(Code.DAYS_100) && totals.days() >= 100);
            if (enabled.get(Code.HARD_PLAN) && !earned.containsKey(Code.HARD_PLAN)) {
                // Completion receipts preserve the difficulty that was actually finished.
                boolean hard = Boolean.TRUE.equals(jdbc.queryForObject("""
                        SELECT EXISTS(SELECT 1 FROM point_transactions
                            WHERE user_id=? AND reason='PLAN_COMPLETED' AND source_type='PLAN'
                              AND source_id=CONCAT(plan_id, ':HARD'))
                        """, Boolean.class, owner));
                grant(owner, earned, Code.HARD_PLAN, hard);
            }
        }
        return Arrays.stream(Code.values()).filter(code -> enabled.get(code) || earned.containsKey(code)).map(code -> new Badge(code, earned.get(code))).toList();
    }

    private void grant(long owner, EnumMap<Code, Instant> earned, Code code, boolean qualifies) {
        if (!qualifies || earned.containsKey(code)) return;
        Instant at = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        jdbc.update("INSERT INTO user_badges(user_id,badge_code,earned_at) VALUES (?,?,?)",
                owner, code.name(), LocalDateTime.ofInstant(at, ZoneOffset.UTC));
        earned.put(code, at);
    }

    private record Totals(long days, int best) {}
    public record Badge(Code code, Instant earnedAt) {}
}
