package stu.edu.vn.englishbackend;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import stu.edu.vn.englishbackend.daily.DailyPlanService;
import stu.edu.vn.englishbackend.items.StreakFreezeService;
import stu.edu.vn.englishbackend.settings.LearningSettings;
import stu.edu.vn.englishbackend.daily.DailyPlanService.TaskType;
import stu.edu.vn.englishbackend.leaderboard.WeeklyLeaderboardService;
import stu.edu.vn.englishbackend.auth.AuthDtos;
import stu.edu.vn.englishbackend.auth.AuthService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "DB_INTEGRATION_ENABLED", matches = "true")
class ContentNotebookIntegrationTest {
    private static final String NOTEBOOK = "/me/notebook";
    private static final String PASSWORD = "test-notebook-password-123";
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<Long> users = new ArrayList<>();
    private final List<Long> topics = new ArrayList<>();
    private final List<Long> quizVersions = new ArrayList<>();
    private final List<Long> storyVersions = new ArrayList<>();

    @Autowired JdbcTemplate jdbc;
    @Autowired AuthService auth;
    @Autowired DailyPlanService plans;
    @Autowired StreakFreezeService freeze;
    @Autowired PlatformTransactionManager transactions;
    @Value("${local.server.port}") int port;

    @AfterEach
    void cleanup() {
        for (long quiz : quizVersions.reversed()) {
            jdbc.update("DELETE FROM quiz_answers WHERE quiz_id = ?", quiz);
            jdbc.update("DELETE FROM quiz_attempts WHERE quiz_id = ?", quiz);
            jdbc.update("DELETE FROM quiz_questions WHERE quiz_id = ?", quiz);
            jdbc.update("DELETE FROM quizzes WHERE id = ?", quiz);
        }
        for (long user : users) {
            jdbc.update("DELETE a FROM quiz_answers a JOIN quiz_attempts t ON t.attempt_id=a.attempt_id WHERE t.user_id=?", user);
            jdbc.update("DELETE FROM quiz_attempts WHERE user_id=?", user);
            jdbc.update("DELETE FROM user_badges WHERE user_id=?", user);
            jdbc.update("DELETE FROM streak_freeze_uses WHERE user_id=?", user);
            jdbc.update("DELETE FROM point_transactions WHERE user_id=?", user);
            jdbc.update("DELETE t FROM daily_tasks t JOIN daily_plans p ON p.id=t.plan_id WHERE p.user_id=?", user);
            jdbc.update("DELETE FROM daily_plans WHERE user_id=?", user);
            jdbc.update("DELETE FROM daily_flashcard_sessions WHERE user_id=?", user);
            jdbc.update("DELETE FROM daily_study_sessions WHERE user_id=?", user);
            jdbc.update("DELETE a FROM story_answers a JOIN story_attempts t ON t.attempt_id=a.attempt_id WHERE t.user_id=?", user);
            jdbc.update("DELETE FROM story_attempts WHERE user_id=?", user);
            jdbc.update("DELETE FROM notebook_entries WHERE user_id = ?", user);
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", user);
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
        for (long story : storyVersions.reversed()) {
            jdbc.update("DELETE FROM story_keywords WHERE story_id = ?", story);
            jdbc.update("DELETE FROM stories WHERE id = ?", story);
        }
        for (long topic : topics) {
            jdbc.update("DELETE FROM vocabulary WHERE topic_id = ?", topic);
            jdbc.update("DELETE FROM topics WHERE id = ?", topic);
        }
    }

    @Test
    void adminLearningSettingsApplyWithoutRewritingLearnerHistory() throws Exception {
        String path = "/admin/learning-settings";
        var admin = admin();
        var existing = learner();
        var next = learner();
        dailyQuiz();
        String today = "/me/daily-plans/today";
        var oldPlan = json.readTree(call("POST", today, existing, null, 200).body());

        var previous = jdbc.queryForMap("SELECT revision, settings FROM learning_settings WHERE id=1");
        try {
            String original = call("GET", path, admin, null, 200).body();
            int revision = json.readTree(original).path("revision").asInt();
            String update = """
                    {"revision":%d,"settings":{
                      "daily":{"taskPoints":12,"easy":{"minutes":12,"completionBonus":6,"extraCap":19},
                        "medium":{"minutes":20,"completionBonus":30,"extraCap":40},
                        "hard":{"minutes":30,"completionBonus":70,"extraCap":75}},
                      "badges":{"streak7":false,"streak30":true,"days100":true,"hardPlan":true},
                      "item":{"available":true,"price":120,"capacity":1}
                    }}
                    """.formatted(revision);
            call("GET", path, null, null, 401);
            call("PUT", path, existing, update, 403);
            call("PUT", path, admin, update.replace("\"minutes\":12", "\"minutes\":45"), 422);
            var saved = json.readTree(call("PUT", path, admin, update, 200).body());
            assertThat(saved.path("revision").asInt()).isEqualTo(revision + 1);
            call("PUT", path, admin, update, 409);
            assertThat(get(path, admin)).isEqualTo(saved);

            assertThat(json.readTree(call("POST", today, existing, null, 200).body())).isEqualTo(oldPlan);
            var newPlan = json.readTree(call("POST", today, next, null, 200).body());
            assertThat(newPlan.path("requiredSeconds").asInt()).isEqualTo(720);
            assertThat(newPlan.path("options").get(0).path("basePoints").asInt()).isEqualTo(42);
            long topic = newPlan.path("tasks").get(0).path("targetId").asLong();
            String session = UUID.randomUUID().toString();
            String start = "/me/flashcard-sessions";
            var opened = json.readTree(call("POST", start, next,
                    json.writeValueAsString(Map.of("sessionId", session, "topicId", topic)), 200).body());
            call("PUT", start + "/" + session + "/completion", next,
                    json.writeValueAsString(Map.of("reviewedVocabularyIds", opened.path("vocabularyIds"))), 200);
            assertThat(get("/me/point-transactions", next).get(0).path("delta").asInt()).isEqualTo(12);

            var historic = java.time.LocalDate.of(2024, 1, 1);
            seedCompleted(existing.user().id(), historic, 7);
            jdbc.update("INSERT INTO user_badges (user_id,badge_code,earned_at) VALUES (?,'STREAK_7',?)",
                    existing.user().id(), historic.atStartOfDay());
            seedCompleted(next.user().id(), historic, 7);
            assertThat(earnedCodes(badges(existing, ""))).containsExactly("STREAK_7");
            assertThat(badges(next, "").toString()).doesNotContain("STREAK_7");

            leaderboardPoints(next.user().id(), 250, "PLAN_COMPLETED", LocalDateTime.now(ZoneOffset.UTC));
            String purchase = "/me/item-shop/streak-freeze/purchases/" + UUID.randomUUID();
            assertThat(json.readTree(call("PUT", purchase + "?expectedPrice=100", next, null, 409).body())
                    .path("code").asString()).isEqualTo("ITEM_PRICE_CHANGED");
            var bought = json.readTree(call("PUT", purchase + "?expectedPrice=120", next, null, 200).body());
            assertThat(bought.path("quantity").asInt()).isEqualTo(1);
            assertThat(get("/me/point-transactions", next).get(0).path("delta").asInt()).isEqualTo(-120);
            call("PUT", path, admin, update.replace("\"revision\":" + revision, "\"revision\":" + (revision + 1))
                    .replace("\"available\":true", "\"available\":false"), 200);
            call("PUT", purchase + "?expectedPrice=120", next, null, 200);
            assertThat(json.readTree(call("PUT", "/me/item-shop/streak-freeze/purchases/" + UUID.randomUUID(),
                    next, null, 409).body()).path("code").asString()).isEqualTo("ITEM_UNAVAILABLE");
        } finally {
            jdbc.update("UPDATE learning_settings SET revision=?, settings=? WHERE id=1",
                    previous.get("revision"), previous.get("settings"));
        }
    }

    @Test
    void weeklyLeaderboardRequiresAuthAndScopesPersonalStanding() throws Exception {
        var a = learner();
        var b = learner();
        String path = "/me/weekly-leaderboard";
        assertThat(call("GET", path, null).statusCode()).isEqualTo(401);
        var monday = java.time.LocalDate.parse(get(path, a).path("weekStart").asString());
        long owner = b.user().id();
        leaderboardPoints(owner, 40, "PLAN_COMPLETED", monday.atStartOfDay());
        var board = get(path + "?userId=" + owner, a);
        assertThat(board.path("weekEndExclusive").asString()).isEqualTo(monday.plusWeeks(1).toString());
        assertThat(board.path("me").path("points").asLong()).isZero();
        assertThat(board.path("me").path("rank").isNull()).isTrue();
        assertThat(get(path, b).path("me").path("points").asLong()).isEqualTo(40);
        assertThat(board.path("entries").toString()).doesNotContain("userId", "email", b.user().email());
    }

    @Test
    void weeklyLeaderboardUsesVietnamBoundariesAndLearningRewards() {
        var monday = java.time.LocalDate.of(2042, 1, 6);
        var start = monday.atStartOfDay().minusHours(7);
        long owner = learner().user().id();
        long other = learner().user().id();
        leaderboardPoints(owner, 100, "PLAN_COMPLETED", start.minusNanos(1_000_000));
        leaderboardPoints(owner, 30, "PLAN_COMPLETED", start);
        leaderboardPoints(owner, 10, "PLAN_COMPLETED", start.plusWeeks(1).minusNanos(1_000_000));
        leaderboardPoints(owner, 500, "PLAN_COMPLETED", start.plusWeeks(1));
        jdbc.update("""
                INSERT INTO point_transactions (user_id,delta,reason,source_type,source_id,created_at)
                VALUES (?,-100,'ITEM_PURCHASE','STREAK_FREEZE',?,?)
                """, owner, UUID.randomUUID().toString(), start);
        leaderboardPoints(owner, 80, "ITEM_REFUND", start);
        leaderboardPoints(admin().user().id(), 4000, "PLAN_COMPLETED", start);
        var before = leaderboardAt(start.minusNanos(1_000_000)).current(other);
        assertThat(before.weekEndExclusive()).isEqualTo(monday);
        assertThat(before.entries()).hasSize(1);
        assertThat(before.me().rank()).isNull();
        var current = leaderboardAt(start).current(owner);
        assertThat(current.weekStart()).isEqualTo(monday);
        assertThat(current.entries()).extracting(WeeklyLeaderboardService.Entry::points).containsExactly(40L);
        assertThat(current.me().rank()).isEqualTo(1L);
        assertThat(leaderboardAt(start.plusWeeks(1)).current(owner).me().points()).isEqualTo(500);
        var empty = leaderboardAt(start.plusWeeks(2)).current(owner);
        assertThat(empty.entries()).isEmpty();
        assertThat(empty.me()).isEqualTo(new WeeklyLeaderboardService.Standing(0, null));
    }

    @Test
    void weeklyLeaderboardLimitsRowsAndPreservesRankOutsideTop() {
        var start = LocalDateTime.of(2042, 1, 12, 17, 0);
        long owner = learner().user().id();
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE id=?", String.class, owner);
        var insert = new SimpleJdbcInsert(jdbc).withTableName("users")
                .usingColumns("display_name", "email", "password_hash").usingGeneratedKeyColumns("id");
        for (int i = 0; i < 20; i++) {
            long user = insert.executeAndReturnKey(Map.of("display_name", "Học viên " + i,
                    "email", UUID.randomUUID() + "@example.test", "password_hash", hash)).longValue();
            users.add(user);
            leaderboardPoints(user, i < 2 ? 50 : 40, "PLAN_COMPLETED", start);
        }
        leaderboardPoints(owner, 10, "PLAN_COMPLETED", start);
        var board = leaderboardAt(start).current(owner);
        assertThat(board.entries()).hasSize(20);
        assertThat(board.entries().subList(0, 3)).extracting(WeeklyLeaderboardService.Entry::rank)
                .containsExactly(1L, 1L, 3L);
        assertThat(board.me()).isEqualTo(new WeeklyLeaderboardService.Standing(10, 21L));
    }

    private WeeklyLeaderboardService leaderboardAt(LocalDateTime utc) {
        return new WeeklyLeaderboardService(jdbc, Clock.fixed(utc.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    }

    private void leaderboardPoints(long owner, int points, String reason, LocalDateTime utc) {
        var date = utc.plusHours(7).toLocalDate();
        jdbc.update("INSERT IGNORE INTO daily_plans (user_id,plan_date,difficulty) VALUES (?,?,'EASY')", owner, date);
        long plan = jdbc.queryForObject("SELECT id FROM daily_plans WHERE user_id=? AND plan_date=?",
                Long.class, owner, date);
        jdbc.update("""
                INSERT INTO point_transactions (user_id,plan_id,delta,reason,source_type,source_id,created_at)
                VALUES (?,?,?,?,'PLAN',?,?)
                """, owner, plan, points, reason, UUID.randomUUID().toString(), utc);
    }

    @Test
    void itemShopPurchasesAreIdempotentScopedAndSerialized() throws Exception {
        var learner = learner();
        var empty = learner();
        String shop = "/me/item-shop";
        String purchase = shop + "/streak-freeze/purchases/";
        long owner = learner.user().id();
        var now = LocalDateTime.now(ZoneOffset.UTC);
        leaderboardPoints(owner, 250, "PLAN_COMPLETED", now);
        call("POST", shop + "/snapshot", null, null, 401);
        call("POST", shop + "/snapshot", admin(), null, 403);
        call("PUT", purchase + "not-a-uuid", learner, null, 422);
        assertThat(json.readTree(call("PUT", purchase + UUID.randomUUID(), empty, null, 409).body())
                .path("code").asString()).isEqualTo("INSUFFICIENT_POINTS");
        String first = purchase + UUID.randomUUID();
        var a = http.sendAsync(request("PUT", first, learner), HttpResponse.BodyHandlers.ofString());
        var b = http.sendAsync(request("PUT", first, learner), HttpResponse.BodyHandlers.ofString());
        for (var reply : List.of(a, b)) {
            var response = reply.get(15, TimeUnit.SECONDS);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(json.readTree(response.body()).path("balance").asLong()).isEqualTo(150);
        }
        var c = http.sendAsync(request("PUT", purchase + UUID.randomUUID(), learner), HttpResponse.BodyHandlers.ofString());
        var d = http.sendAsync(request("PUT", purchase + UUID.randomUUID(), learner), HttpResponse.BodyHandlers.ofString());
        assertThat(List.of(c.get(15, TimeUnit.SECONDS).statusCode(), d.get(15, TimeUnit.SECONDS).statusCode()))
                .containsExactlyInAnyOrder(200, 409);
        assertThat(json.readTree(call("PUT", purchase + UUID.randomUUID(), learner, null, 409).body())
                .path("code").asString()).isEqualTo("ITEM_LIMIT");
        var stock = json.readTree(call("POST", shop + "/snapshot?userId=" + empty.user().id(), learner, null, 200).body());
        assertThat(stock.path("balance").asLong()).isEqualTo(50);
        assertThat(stock.path("quantity").asInt()).isEqualTo(2);
        var purchaseRow = get("/me/point-transactions", learner).get(0);
        assertThat(purchaseRow.path("planId").isNull()).isTrue();
        assertThat(purchaseRow.path("delta").asInt()).isEqualTo(-100);
        assertThat(get("/me/earned-xp", learner).path("earnedXp").asLong()).isEqualTo(250);
        assertThat(get("/me/weekly-leaderboard", learner).path("me").path("points").asLong()).isEqualTo(250);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE user_id=? AND reason='ITEM_PURCHASE'",
                Integer.class, owner)).isEqualTo(2);
    }

    @Test
    void itemShopFreezesTwoClosedDaysAndCountsOnlyCompletedDays() {
        long owner = learner().user().id();
        var friday = java.time.LocalDate.of(2043, 2, 6);
        var closeSunday = friday.plusDays(3).atStartOfDay().minusHours(7).toInstant(ZoneOffset.UTC);
        seedCompleted(owner, friday, 6);
        seedCard(owner, closeSunday.minus(Duration.ofDays(2)).minusMillis(1));
        seedCard(owner, closeSunday.minusMillis(1));
        var sixth = new TransactionTemplate(transactions).execute(status -> {
            plans.lockOwner(owner);
            freeze.settleClosedDays(owner, closeSunday);
            assertThat(protectedDates(owner)).containsExactly(friday.plusDays(1));
            freeze.settleClosedDays(owner, closeSunday.plusSeconds(30));
            freeze.settleClosedDays(owner, closeSunday.plusSeconds(30));
            return freeze.previousStreak(owner, friday.plusDays(3));
        });
        assertThat(sixth).isEqualTo(6);
        assertThat(protectedDates(owner)).containsExactly(friday.plusDays(1), friday.plusDays(2));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM daily_plans WHERE user_id=?", Integer.class, owner))
                .isEqualTo(1);
        assertThat(previousStreak(owner, friday.plusDays(4))).isZero();
    }

    @Test
    void itemShopMidnightHeartbeatCompletesYesterdayBeforeFreezeCanSpend() {
        long owner = learner().user().id();
        var day = java.time.LocalDate.of(2043, 3, 6);
        seedCompleted(owner, day.minusDays(1), 1);
        var midnight = day.plusDays(1).atStartOfDay().minusHours(7).toInstant(ZoneOffset.UTC);
        seedCard(owner, midnight.minus(Duration.ofHours(1)));
        long plan = new SimpleJdbcInsert(jdbc).withTableName("daily_plans")
                .usingColumns("user_id", "plan_date", "difficulty", "active_millis").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("user_id", owner, "plan_date", day, "difficulty", "EASY",
                        "active_millis", 590_000)).longValue();
        var insert = new SimpleJdbcInsert(jdbc).withTableName("daily_tasks")
                .usingColumns("plan_id", "slot_number", "task_type", "target_id", "completed_at");
        insert.execute(Map.of("plan_id", plan, "slot_number", 1, "task_type", "FLASHCARD", "target_id", 1,
                "completed_at", LocalDateTime.ofInstant(midnight.minusSeconds(60), ZoneOffset.UTC)));
        UUID session = UUID.randomUUID();
        var starting = new DailyPlanService(jdbc, Clock.fixed(midnight.minusSeconds(10), ZoneOffset.UTC), json, freeze,
                new LearningSettings(jdbc, json));
        var receiving = new DailyPlanService(jdbc, Clock.fixed(midnight.plusSeconds(10), ZoneOffset.UTC), json, freeze,
                new LearningSettings(jdbc, json));
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            starting.startStudy(owner, session);
            freeze.settleClosedDays(owner, midnight.plusSeconds(5));
            assertThat(protectedDates(owner)).isEmpty();
            receiving.heartbeat(owner, session, 1);
            freeze.settleClosedDays(owner, midnight.plusSeconds(30));
        });
        assertThat(protectedDates(owner)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT streak_count FROM daily_plans WHERE id=?", Integer.class, plan))
                .isEqualTo(2);
    }

    @Test
    void itemShopNextCompletedPlanContinuesStreakAndUsesExistingMultiplier() {
        long owner = learner().user().id();
        var day = java.time.LocalDate.of(2043, 5, 6);
        Instant now = day.atTime(12, 0).toInstant(ZoneOffset.UTC);
        seedCompleted(owner, day.minusDays(2), 6);
        seedCard(owner, now.minus(Duration.ofDays(1)));
        jdbc.update("""
                INSERT INTO daily_plans (user_id,plan_date,difficulty,active_millis)
                VALUES (?,?,'EASY',600000)
                """, owner, day);
        long planId = jdbc.queryForObject("SELECT id FROM daily_plans WHERE user_id=? AND plan_date=?",
                Long.class, owner, day);
        jdbc.update("""
                INSERT INTO daily_tasks(plan_id,slot_number,task_type,target_id,story_mode,completed_at)
                VALUES (?,1,'FLASHCARD',1,NULL,?), (?,2,'QUIZ',1,NULL,?), (?,3,'STORY',1,'EASY',NULL)
                """, planId, day.atTime(10, 0), planId, day.atTime(11, 0), planId);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            plans.lockOwner(owner);
            plans.recordCompletion(owner, TaskType.STORY, UUID.randomUUID().toString(), 1, "EASY", now);
        });
        assertThat(protectedDates(owner)).containsExactly(day.minusDays(1));
        assertThat(jdbc.queryForObject("SELECT streak_count FROM daily_plans WHERE id=?", Integer.class, planId))
                .isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT SUM(delta) FROM point_transactions WHERE plan_id=?",
                Integer.class, planId)).isEqualTo(42);
    }

    @Test
    void itemShopCannotRetroactivelyProtectAClosedDay() {
        long owner = learner().user().id();
        var day = java.time.LocalDate.of(2043, 4, 8);
        seedCompleted(owner, day, 4);
        seedCard(owner, day.plusDays(2).atStartOfDay().minusHours(7).toInstant(ZoneOffset.UTC));
        assertThat(previousStreak(owner, day.plusDays(3))).isZero();
        assertThat(protectedDates(owner)).isEmpty();
    }

    private int previousStreak(long owner, java.time.LocalDate day) {
        return new TransactionTemplate(transactions).execute(status -> {
            plans.lockOwner(owner);
            return freeze.previousStreak(owner, day);
        });
    }

    private List<java.time.LocalDate> protectedDates(long owner) {
        return jdbc.queryForList("SELECT protected_date FROM streak_freeze_uses WHERE user_id=? ORDER BY protected_date",
                java.time.LocalDate.class, owner);
    }

    private void seedCompleted(long owner, java.time.LocalDate day, int streak) {
        jdbc.update("""
                INSERT INTO daily_plans (user_id,plan_date,difficulty,streak_count,completed_at)
                VALUES (?,?,'EASY',?,?)
                """, owner, day, streak, day.atTime(12, 0));
    }

    private void seedCard(long owner, Instant at) {
        jdbc.update("""
                INSERT INTO point_transactions(user_id,delta,reason,source_type,source_id,created_at)
                VALUES (?,-100,'ITEM_PURCHASE','STREAK_FREEZE',?,?)
                """, owner, UUID.randomUUID().toString(), LocalDateTime.ofInstant(at, ZoneOffset.UTC));
    }

    @Test
    void badgeSnapshotScopesHistoryAndGrantsEachBadgeOnceInParallel() throws Exception {
        var a = learner();
        var b = learner();
        long owner = a.user().id();
        seedCompleted(owner, java.time.LocalDate.of(2042, 1, 1), 7);
        String path = "/me/badges/snapshot";
        call("POST", path, null, null, 401);
        call("POST", path, admin(), null, 403);
        var first = http.sendAsync(request("POST", path, a), HttpResponse.BodyHandlers.ofString());
        var second = http.sendAsync(request("POST", path, a), HttpResponse.BodyHandlers.ofString());
        var one = first.get(15, TimeUnit.SECONDS);
        var two = second.get(15, TimeUnit.SECONDS);
        assertThat(one.statusCode()).isEqualTo(200);
        assertThat(two.statusCode()).isEqualTo(200);
        assertThat(json.readTree(one.body())).isEqualTo(json.readTree(two.body()));
        assertThat(earnedCodes(json.readTree(one.body()))).containsExactly("STREAK_7");
        assertThat(earnedCodes(badges(b, "?userId=" + owner))).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_badges WHERE user_id=?", Integer.class, owner))
                .isEqualTo(1);
    }

    @Test
    void badgeStreakThresholdsAndAwardsSurviveBrokenStreak() throws Exception {
        var learner = learner();
        long owner = learner.user().id();
        var day = java.time.LocalDate.of(2042, 2, 1);
        seedCompleted(owner, day, 6);
        assertThat(earnedCodes(badges(learner, ""))).isEmpty();
        seedCompleted(owner, day.plusDays(1), 7);
        var seven = badges(learner, "");
        assertThat(earnedCodes(seven)).containsExactly("STREAK_7");
        seedCompleted(owner, day.plusDays(23), 29);
        assertThat(earnedCodes(badges(learner, ""))).containsExactly("STREAK_7");
        seedCompleted(owner, day.plusDays(24), 30);
        assertThat(earnedCodes(badges(learner, ""))).containsExactly("STREAK_7", "STREAK_30");
        seedCompleted(owner, day.plusDays(30), 1);
        var broken = badges(learner, "");
        assertThat(earnedCodes(broken)).containsExactly("STREAK_7", "STREAK_30");
        assertThat(broken.get(0)).isEqualTo(seven.get(0));
    }

    @Test
    void badgeCumulativeDaysExcludeFreezeAndKeepPreviouslyCompletedUpgrade() throws Exception {
        var learner = learner();
        long owner = learner.user().id();
        var oldest = java.time.LocalDate.of(2042, 3, 1);
        for (int i = 0; i < 99; i++) seedCompleted(owner, oldest.plusDays(2L * i), 1);
        var last = oldest.plusDays(196);
        var resumed = last.plusDays(2);
        seedCard(owner, last.atTime(10, 0).toInstant(ZoneOffset.UTC));
        assertThat(previousStreak(owner, resumed)).isEqualTo(1);
        assertThat(protectedDates(owner)).containsExactly(last.plusDays(1));
        assertThat(earnedCodes(badges(learner, ""))).isEmpty();
        seedCompleted(owner, resumed, 2);
        jdbc.update("UPDATE daily_plans SET difficulty='MEDIUM',completed_at=NULL WHERE user_id=? AND plan_date=?",
                owner, resumed);
        assertThat(earnedCodes(badges(learner, ""))).containsExactly("DAYS_100");
    }

    @Test
    void badgeHardPlanRequiresReceiptOfCompletedHardDifficulty() throws Exception {
        var learner = learner();
        long owner = learner.user().id();
        var day = java.time.LocalDate.of(2042, 10, 6);
        Instant completedAt = day.atTime(12, 0).toInstant(ZoneOffset.UTC);
        seedCompleted(owner, day, 1);
        long id = jdbc.queryForObject("SELECT id FROM daily_plans WHERE user_id=? AND plan_date=?",
                Long.class, owner, day);
        jdbc.update("""
                INSERT INTO point_transactions(user_id,plan_id,delta,reason,source_type,source_id,created_at)
                VALUES (?, ?,35,'PLAN_COMPLETED','PLAN',?,?)
                """, owner, id, id + ":EASY", day.atTime(9, 0));
        jdbc.update("UPDATE daily_plans SET difficulty='HARD',completed_at=NULL,active_millis=1800000 WHERE id=?", id);
        jdbc.update("""
                INSERT INTO daily_tasks(plan_id,slot_number,task_type,target_id,story_mode)
                VALUES (?,1,'STORY',1,'HARD')
                """, id);
        assertThat(earnedCodes(badges(learner, ""))).isEmpty();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            plans.lockOwner(owner);
            plans.recordCompletion(owner, TaskType.STORY, UUID.randomUUID().toString(), 1, "HARD", completedAt);
        });
        assertThat(earnedCodes(badges(learner, ""))).containsExactly("HARD_PLAN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_badges WHERE user_id=?", Integer.class, owner))
                .isEqualTo(1);
    }

    private JsonNode badges(AuthDtos.Session session, String query) throws Exception {
        return json.readTree(call("POST", "/me/badges/snapshot" + query, session, null, 200).body());
    }

    private List<String> earnedCodes(JsonNode badges) {
        assertThat(badges.size()).isEqualTo(4);
        var codes = new ArrayList<String>();
        for (JsonNode badge : badges) {
            assertThat(badge.has("earnedAt")).isTrue();
            if (!badge.path("earnedAt").isNull()) {
                Instant.parse(badge.path("earnedAt").asString());
                codes.add(badge.path("code").asString());
            }
        }
        return codes;
    }

    @Test
    void catalogShowsOnlyPublishedContentWithMatchingCounts() throws Exception {
        var learner = learner();
        long hidden = topic("HIDDEN");
        word(hidden);
        long empty = topic("PUBLISHED");
        JsonNode catalog = get("/topics", learner);
        assertThat(ids(catalog)).containsExactly(1L, 2L, 3L);
        for (JsonNode topic : catalog) {
            var words = get(vocabularyPath(topic.path("id").asLong()), learner);
            assertThat(words.size()).isEqualTo(topic.path("wordCount").asInt());
            assertThat(ids(words)).isSorted();
        }
        assertThat(ids(get(vocabularyPath(1), learner))).containsExactly(101L, 102L, 103L, 104L, 105L, 106L);
        assertThat(get(vocabularyPath(3), learner).get(5).path("exampleVi").isNull()).isTrue();
        assertThat(get(vocabularyPath(empty), learner).size()).isZero();
        assertThat(call("GET", vocabularyPath(hidden), learner).statusCode()).isEqualTo(404);
        assertThat(call("GET", vocabularyPath(90), learner).statusCode()).isEqualTo(404);
        assertThat(call("GET", vocabularyPath(Long.MAX_VALUE), learner).statusCode()).isEqualTo(404);

        long visibleWord = word(empty);
        var extraTopic = get("/topics", learner).get(3);
        assertThat(extraTopic.path("id").asLong()).isEqualTo(empty);
        assertThat(extraTopic.path("description").isNull()).isTrue();
        assertThat(ids(get(vocabularyPath(empty), learner))).containsExactly(visibleWord);
    }

    @Test
    void profileReadAndWriteStayScopedToAuthenticatedAccount() throws Exception {
        var a = learner();
        var b = learner();
        String path = "/me?userId=" + b.user().id();
        var original = get("/me", b);
        assertThat(original.path("id").asLong()).isEqualTo(b.user().id());
        assertThat(get(path, a).path("id").asLong()).isEqualTo(a.user().id());

        String change = json.writeValueAsString(Map.of(
                "userId", b.user().id(), "displayName", "Tên mới của A"));
        var renamed = json.readTree(call("PATCH", path, a, change, 200).body());
        assertThat(renamed.path("id").asLong()).isEqualTo(a.user().id());
        assertThat(get("/me", a).path("displayName").asString()).isEqualTo("Tên mới của A");
        assertThat(get("/me", b)).isEqualTo(original);
    }

    @Test
    void repeatedAndConcurrentSavesKeepOriginalTimestampAndIsolateAccounts() throws Exception {
        var a = learner();
        var b = learner();
        assertThat(get(NOTEBOOK, a).size()).isZero();
        var first = http.sendAsync(request("PUT", NOTEBOOK + "/101", a), HttpResponse.BodyHandlers.ofString());
        var second = http.sendAsync(request("PUT", NOTEBOOK + "/101", a), HttpResponse.BodyHandlers.ofString());
        assertThat(first.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(204);
        assertThat(second.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(204);
        long aId = a.user().id();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notebook_entries WHERE user_id = ?",
                Integer.class, aId)).isEqualTo(1);
        var savedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbc.update("UPDATE notebook_entries SET saved_at = ? WHERE user_id = ? AND vocabulary_id = 101", savedAt, aId);
        assertThat(call("PUT", NOTEBOOK + "/101", a).statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT saved_at FROM notebook_entries WHERE user_id = ? AND vocabulary_id = 101",
                LocalDateTime.class, aId)).isEqualTo(savedAt);
        assertThat(call("PUT", NOTEBOOK + "/102", a).statusCode()).isEqualTo(204);
        assertThat(call("PUT", NOTEBOOK + "/103", a).statusCode()).isEqualTo(204);
        jdbc.update("UPDATE notebook_entries SET saved_at = ? WHERE user_id = ? AND vocabulary_id IN (102, 103)",
                savedAt.plusDays(1), aId);
        assertThat(ids(get(NOTEBOOK, a))).containsExactly(103L, 102L, 101L);

        assertThat(get(NOTEBOOK + "?userId=" + aId, b).size()).isZero();
        assertThat(call("DELETE", NOTEBOOK + "/101?userId=" + aId, b).statusCode()).isEqualTo(204);
        assertThat(ids(get(NOTEBOOK, a))).containsExactly(103L, 102L, 101L);
        assertThat(call("PUT", NOTEBOOK + "/101", b).statusCode()).isEqualTo(204);
        assertThat(call("DELETE", NOTEBOOK + "/101", a).statusCode()).isEqualTo(204);
        assertThat(ids(get(NOTEBOOK, b))).containsExactly(101L);
    }

    @Test
    void hiddenEntriesStaySavedUntilRemovedAndCannotBeNewlySaved() throws Exception {
        var learner = learner();
        long topic = topic("PUBLISHED");
        long word = word(topic);
        String entry = NOTEBOOK + "/" + word;
        assertThat(call("PUT", entry, learner).statusCode()).isEqualTo(204);
        jdbc.update("UPDATE vocabulary SET status = 'HIDDEN' WHERE id = ?", word);
        assertThat(get(NOTEBOOK, learner).size()).isZero();
        assertThat(call("PUT", entry, learner).statusCode()).isEqualTo(404);
        jdbc.update("UPDATE vocabulary SET status = 'PUBLISHED' WHERE id = ?", word);
        assertThat(ids(get(NOTEBOOK, learner))).containsExactly(word);
        jdbc.update("UPDATE topics SET status = 'HIDDEN' WHERE id = ?", topic);
        assertThat(get(NOTEBOOK, learner).size()).isZero();
        assertThat(call("PUT", entry, learner).statusCode()).isEqualTo(404);
        assertThat(call("DELETE", entry, learner).statusCode()).isEqualTo(204);
        assertThat(call("DELETE", entry, learner).statusCode()).isEqualTo(204);
        jdbc.update("UPDATE topics SET status = 'PUBLISHED' WHERE id = ?", topic);
        assertThat(get(NOTEBOOK, learner).size()).isZero();
        for (long unavailable : new long[]{901, 902, Long.MAX_VALUE}) {
            assertThat(call("PUT", NOTEBOOK + "/" + unavailable, learner).statusCode()).isEqualTo(404);
        }
    }

    @Test
    void routesRequireValidBearerAndRejectInvalidIds() throws Exception {
        for (String path : List.of("/topics", vocabularyPath(1), NOTEBOOK)) {
            assertThat(call("GET", path, null).statusCode()).isEqualTo(401);
        }
        for (String method : List.of("PUT", "DELETE")) {
            assertThat(call(method, NOTEBOOK + "/101", null).statusCode()).isEqualTo(401);
        }
        var learner = learner();
        for (String invalid : List.of("0", "-1", "abc", "9223372036854775808")) {
            assertValidationError(call("GET", "/topics/" + invalid + "/vocabulary", learner));
            assertValidationError(call("PUT", NOTEBOOK + "/" + invalid, learner));
            assertValidationError(call("DELETE", NOTEBOOK + "/" + invalid, learner));
        }
        assertThat(call("POST", NOTEBOOK + "/101", learner).statusCode()).isEqualTo(403);
        assertThat(call("POST", "/auth/logout", learner).statusCode()).isEqualTo(204);
        assertThat(call("GET", NOTEBOOK, learner).statusCode()).isEqualTo(401);
        assertThat(call("PUT", NOTEBOOK + "/101", learner).statusCode()).isEqualTo(401);
    }

    @Test
    void adminImportsAndPublishesSelectedVocabularyAndRetryPreservesExistingIds() throws Exception {
        String path = "/admin/vocabulary/import";
        var admin = admin();
        var learner = learner();
        long topicId = topic("PUBLISHED");
        long existingId = word(topicId);
        call("PUT", NOTEBOOK + "/" + existingId, learner, null, 204);
        String input = """
                {"topicId":%d,"sourceCommit":"1234567890123456789012345678901234567890","entries":[
                  {"sourceId":"sample","word":"SAMPLE","phonetic":"/s/","meaningVi":"không ghi đè","exampleEn":"A sample."},
                  {"sourceId":"airport","word":"airport","phonetic":"/eəpɔːt/","meaningVi":"sân bay","exampleEn":"At the airport."},
                  {"sourceId":"hotel","word":"hotel","phonetic":"/həʊtel/","exampleEn":"At the hotel."},
                  {"sourceId":"airport","word":"airfield","phonetic":"/eəfiːld/","meaningVi":"sân bay","exampleEn":"At the airfield."}
                ]}
                """.formatted(topicId);

        call("POST", path + "/preview", null, input, 401);
        call("POST", path, learner, input, 403);
        var preview = json.readTree(call("POST", path + "/preview", admin, input, 200).body());
        assertThat(preview.path("newCount").asInt()).isEqualTo(1);
        assertThat(preview.path("duplicateCount").asInt()).isEqualTo(2);
        assertThat(preview.path("errorCount").asInt()).isEqualTo(1);
        assertThat(preview.path("rows").get(2).path("message").asString()).contains("Nghĩa tiếng Việt");
        assertThat(ids(get("/admin/vocabulary?topicId=" + topicId, admin))).containsExactly(existingId);
        assertThat(ids(get(vocabularyPath(topicId), learner))).containsExactly(existingId);

        var imported = json.readTree(call("POST", path, admin, input, 200).body());
        assertThat(imported.path("importedCount").asInt()).isEqualTo(1);
        var vocabulary = get("/admin/vocabulary?topicId=" + topicId, admin);
        long newId = vocabulary.get(0).path("id").asLong();
        assertThat(ids(vocabulary)).containsExactly(newId, existingId);
        assertThat(vocabulary.get(0).path("status").asString()).isEqualTo("PUBLISHED");
        assertThat(vocabulary.get(0).path("meaningVi").asString()).isEqualTo("sân bay");
        assertThat(vocabulary.get(1).path("meaningVi").asString()).isEqualTo("mẫu");
        assertThat(ids(get(NOTEBOOK, learner))).containsExactly(existingId);
        assertThat(ids(get(vocabularyPath(topicId), learner))).containsExactlyInAnyOrder(existingId, newId);

        jdbc.update("UPDATE vocabulary SET word = 'airport terminal' WHERE id = ?", newId);
        var retried = json.readTree(call("POST", path, admin, input, 200).body());
        assertThat(retried.path("importedCount").asInt()).isZero();
        assertThat(retried.path("duplicateCount").asInt()).isEqualTo(3);
        assertThat(ids(get("/admin/vocabulary?topicId=" + topicId, admin))).containsExactly(newId, existingId);

        call("PUT", NOTEBOOK + "/" + newId, learner, null, 204);
        call("DELETE", "/admin/vocabulary/" + newId, admin, null, 204);
        var restorePreview = json.readTree(call("POST", path + "/preview", admin, input, 200).body());
        assertThat(restorePreview.path("newCount").asInt()).isZero();
        assertThat(restorePreview.path("restorableCount").asInt()).isEqualTo(1);
        assertThat(restorePreview.path("duplicateCount").asInt()).isEqualTo(2);
        assertThat(restorePreview.path("rows").get(1).path("state").asString()).isEqualTo("RESTORE");
        assertThat(ids(get(vocabularyPath(topicId), learner))).containsExactly(existingId);
        assertThat(ids(get(NOTEBOOK, learner))).containsExactly(existingId);

        var restored = json.readTree(call("POST", path, admin, input, 200).body());
        assertThat(restored.path("importedCount").asInt()).isEqualTo(1);
        assertThat(restored.path("restorableCount").asInt()).isEqualTo(1);
        assertThat(ids(get(vocabularyPath(topicId), learner))).containsExactlyInAnyOrder(existingId, newId);
        assertThat(ids(get(NOTEBOOK, learner))).containsExactlyInAnyOrder(existingId, newId);
        var repeated = json.readTree(call("POST", path, admin, input, 200).body());
        assertThat(repeated.path("importedCount").asInt()).isZero();
        assertThat(repeated.path("duplicateCount").asInt()).isEqualTo(3);
    }

    @Test
    void adminPublishesEditsAndHidesContentWithoutLosingNotebookLinks() throws Exception {
        String topicsPath = "/admin/topics";
        String wordsPath = "/admin/vocabulary";
        var learner = learner();
        var admin = admin();
        String draft = """
                {"name":"  Chủ đề Admin kiểm thử  ","description":""}
                """;
        JsonNode created = json.readTree(call("POST", topicsPath, admin, draft, 201).body());
        long topicId = created.path("id").asLong();
        topics.add(topicId);
        String topicPath = topicsPath + "/" + topicId;
        String published = """
                {"name":"Chủ đề Admin kiểm thử","status":"PUBLISHED"}
                """;
        assertThat(created.path("name").asString()).isEqualTo("Chủ đề Admin kiểm thử");
        assertThat(created.path("description").isNull()).isTrue();
        assertThat(created.path("status").asString()).isEqualTo("DRAFT");
        assertThat(get(topicsPath, admin).get(0).path("id").asLong()).isEqualTo(topicId);
        assertThat(call("PUT", topicPath, admin, published, 409).body()).contains("ít nhất một từ");
        assertThat(ids(get("/topics", learner))).doesNotContain(topicId);

        Map<String, Object> wordData = new java.util.HashMap<>(Map.of("topicId", topicId, "word", "sample",
                "phonetic", "/s/", "meaningVi", "mẫu", "exampleEn", "A sample."));
        var word = json.readTree(call("POST", wordsPath, admin, json.writeValueAsString(wordData), 201).body());
        long wordId = word.path("id").asLong();
        String wordPath = wordsPath + "/" + wordId;
        assertThat(word.path("status").asString()).isEqualTo("DRAFT");
        assertThat(ids(get(wordsPath + "?topicId=" + topicId, admin))).containsExactly(wordId);
        assertThat(ids(get(wordsPath + "?topicId=1", admin))).doesNotContain(wordId);
        wordData.put("status", "PUBLISHED");
        call("PUT", wordPath, admin, json.writeValueAsString(wordData), 200);
        assertThat(call("GET", vocabularyPath(topicId), learner).statusCode()).isEqualTo(404);
        call("PUT", topicPath, admin, published, 200);
        assertThat(ids(get("/topics", learner))).contains(topicId);
        assertThat(ids(get(vocabularyPath(topicId), learner))).containsExactly(wordId);
        assertThat(call("PUT", NOTEBOOK + "/" + wordId, learner).statusCode()).isEqualTo(204);

        wordData.remove("status");
        wordData.put("meaningVi", "mẫu đã sửa");
        call("PUT", wordPath, admin, json.writeValueAsString(wordData), 200);
        assertThat(get(vocabularyPath(topicId), learner).get(0).path("meaningVi").asString()).isEqualTo("mẫu đã sửa");
        wordData.put("status", "HIDDEN");
        call("PUT", wordPath, admin, json.writeValueAsString(wordData), 200);
        assertThat(ids(get("/topics", learner))).doesNotContain(topicId);
        var listed = get(topicsPath, admin).get(0);
        assertThat(listed.path("status").asString()).isEqualTo("PUBLISHED");
        assertThat(listed.path("publishedWordCount").asLong()).isZero();
        assertThat(get(NOTEBOOK, learner).isEmpty()).isTrue();

        wordData.put("status", "PUBLISHED");
        call("PUT", wordPath, admin, json.writeValueAsString(wordData), 200);
        call("PUT", topicPath, admin, published.replace("PUBLISHED", "HIDDEN"), 200);
        assertThat(call("GET", vocabularyPath(topicId), learner).statusCode()).isEqualTo(404);
        assertThat(get(NOTEBOOK, learner).isEmpty()).isTrue();
        call("PUT", topicPath, admin, published, 200);
        assertThat(ids(get(NOTEBOOK, learner))).containsExactly(wordId);
        wordData.put("topicId", 1);
        assertValidationError(call("PUT", wordPath, admin, json.writeValueAsString(wordData), 422));

        String quiz = "/admin/quizzes";
        dailyQuiz();
        String question = """
                {"prompt":"Chọn từ đúng","optionA":"one","optionB":"two","optionC":"three","optionD":"four","correctKey":"A"}
                """;
        long quizId = json.readTree(call("POST", quiz, admin, quizInput(topicId, "Quiz cùng chủ đề", question), 201).body())
                .path("quiz").path("id").asLong();
        quizVersions.add(quizId);
        call("POST", quiz + "/" + quizId + "/publish", admin, null, 200);
        String story = "/admin/stories";
        String storyBody = storyInput(10, 5).replace("\"topicId\":1", "\"topicId\":" + topicId)
                .replace("\"vocabularyId\":101", "\"vocabularyId\":" + wordId);
        long storyId = json.readTree(call("POST", story, admin, storyBody, 201).body())
                .path("story").path("id").asLong();
        storyVersions.add(storyId);
        call("POST", story + "/" + storyId + "/publish", admin, null, 200);

        call("DELETE", wordPath, learner, null, 403);
        call("DELETE", wordPath, admin, null, 204);
        assertThat(ids(get(wordsPath, admin))).doesNotContain(wordId);
        assertThat(get(vocabularyPath(topicId), learner)).isEmpty();
        assertThat(get(NOTEBOOK, learner)).isEmpty();
        call("PUT", wordPath, admin, json.writeValueAsString(wordData), 404);
        var reading = get("/stories/" + storyId, learner);
        assertThat(reading.path("content").asString()).contains("They walked home.");
        assertThat(reading.path("keywords")).isEmpty();
        assertThat(get("/stories/" + storyId + "/test?mode=HARD", learner).path("blanks").size()).isEqualTo(5);

        long secondWord = word(topicId);
        String today = "/me/daily-plans/today";
        long plan = json.readTree(call("POST", today, learner, null, 200).body()).path("id").asLong();
        jdbc.update("UPDATE daily_tasks SET target_id=? WHERE plan_id=? AND task_type='FLASHCARD'", topicId, plan);
        jdbc.update("UPDATE daily_tasks SET target_id=? WHERE plan_id=? AND task_type='STORY'", storyId, plan);
        jdbc.update("UPDATE daily_tasks SET target_id=? WHERE plan_id=? AND task_type='QUIZ'", quizId, plan);
        call("DELETE", topicPath, null, null, 401);
        call("DELETE", topicPath, learner, null, 403);
        call("DELETE", topicPath, admin, null, 204);
        assertThat(ids(get(topicsPath, admin))).doesNotContain(topicId);
        assertThat(ids(get(wordsPath, admin))).doesNotContain(secondWord);
        assertThat(ids(get(quiz + "?topicId=" + topicId, admin))).doesNotContain(quizId);
        assertThat(ids(get(story, admin))).doesNotContain(storyId);
        call("GET", quiz + "/" + quizId, admin, null, 404);
        call("GET", story + "/" + storyId, admin, null, 404);
        call("GET", vocabularyPath(topicId), learner, null, 404);
        call("GET", "/stories/" + storyId, learner, null, 404);
        call("PUT", topicPath, admin, published, 404);
        for (var task : json.readTree(call("POST", today, learner, null, 200).body()).path("tasks")) {
            assertThat(task.path("topicId").asLong()).isNotEqualTo(topicId);
        }
    }

    @Test
    void adminRoutesEnforceRolesAndValidateRequests() throws Exception {
        var learner = learner();
        var admin = admin();
        String topicsPath = "/admin/topics";
        String wordsPath = "/admin/vocabulary";
        String topic = "{\"name\":\"Kiểm tra\"}";
        for (String resource : List.of(topicsPath, wordsPath)) {
            for (String method : List.of("GET", "POST", "PUT")) {
                String path = resource + (method.equals("PUT") ? "/1" : "");
                assertThat(call(method, path, null).statusCode()).isEqualTo(401);
                assertThat(call(method, path, learner).statusCode()).isEqualTo(403);
            }
        }
        assertValidationError(call("POST", topicsPath, admin, "{\"name\":\"  \"}", 422));
        assertValidationError(call("POST", topicsPath, admin, "{\"name\":\"Kiểm tra\",\"status\":0}", 422));
        assertValidationError(call("POST", wordsPath, admin, "{\"topicId\":1,\"word\":\"sample\"}", 422));
        assertValidationError(call("PUT", topicsPath + "/0", admin, topic, 422));
        assertValidationError(call("GET", wordsPath + "?topicId=abc", admin, null, 422));
        call("PUT", topicsPath + "/" + Long.MAX_VALUE, admin, topic, 404);
        call("POST", wordsPath, admin, """
                {"topicId":9223372036854775807,"word":"sample","phonetic":"/s/","meaningVi":"mẫu","exampleEn":"A sample."}
                """, 404);
        assertThat(call("POST", "/auth/logout", admin).statusCode()).isEqualTo(204);
        assertThat(call("GET", topicsPath, admin).statusCode()).isEqualTo(401);
    }

    @Test
    void quizPublicationKeepsTheOriginalAndHidesAnswersFromLearners() throws Exception {
        var admin = admin();
        var learner = learner();
        long topicId = topic("PUBLISHED");
        String path = "/admin/quizzes";
        String list = "/topics/" + topicId + "/quizzes";
        assertThat(get(list, learner).size()).isZero();
        assertThat(call("GET", list, null).statusCode()).isEqualTo(401);
        assertThat(call("GET", path, learner).statusCode()).isEqualTo(403);
        assertThat(call("POST", path, null).statusCode()).isEqualTo(401);
        String question = """
                {"prompt":"Chọn từ đúng","optionA":"one","optionB":"two","optionC":"three","optionD":"four",
                "correctKey":"A","explanation":"Giải thích riêng"}
                """;
        String empty = quizInput(topicId, "Đề gốc", "");
        String original = quizInput(topicId, "Đề gốc", question + "," + question.replace("Chọn từ đúng", "Câu kế"));
        var draft = json.readTree(call("POST", path, admin, empty, 201).body());
        long id = draft.path("quiz").path("id").asLong();
        quizVersions.add(id);
        String adminQuiz = path + "/" + id;
        String publicQuiz = "/quizzes/" + id;
        assertThat(draft.path("quiz").path("status").asString()).isEqualTo("DRAFT");
        assertThat(call("GET", publicQuiz, learner).statusCode()).isEqualTo(404);
        assertThat(call("POST", adminQuiz + "/publish", learner).statusCode()).isEqualTo(403);
        call("POST", adminQuiz + "/publish", admin, null, 409);
        assertValidationError(call("PUT", adminQuiz, admin, original.replace("\"A\",", "\"a\","), 422));
        assertValidationError(call("PUT", adminQuiz, admin, original.replace("\"four\"", "\"\""), 422));
        call("PUT", adminQuiz, admin, original, 200);
        call("POST", adminQuiz + "/publish", admin, null, 200);
        var discardedQuiz = json.readTree(call("POST", adminQuiz + "/draft", admin, null, 200).body());
        long discardedQuizId = discardedQuiz.path("quiz").path("id").asLong();
        quizVersions.add(discardedQuizId);
        String discardedQuizPath = path + "/" + discardedQuizId;
        call("DELETE", discardedQuizPath, null, null, 401);
        call("DELETE", discardedQuizPath, learner, null, 403);
        call("POST", discardedQuizPath + "/hide", admin, null, 200);
        call("DELETE", discardedQuizPath, admin, null, 204);
        call("GET", discardedQuizPath, admin, null, 404);
        assertThat(ids(get(list, learner))).containsExactly(id);
        assertThat(ids(get(path + "?topicId=" + topicId, admin))).containsExactly(id);
        var publicResponse = call("GET", publicQuiz, learner, null, 200);
        assertThat(publicResponse.body()).doesNotContain("correctKey", "explanation", "Giải thích riêng");
        var questions = json.readTree(publicResponse.body()).path("questions");
        assertThat(questions.get(0).path("prompt").asString()).isEqualTo("Chọn từ đúng");
        assertThat(questions.get(1).path("prompt").asString()).isEqualTo("Câu kế");
        assertThat(questions.get(0).path("options").valueStream().map(option -> option.path("key").asString()))
                .containsExactly("A", "B", "C", "D");
        call("PUT", adminQuiz, admin, empty, 409);

        var first = http.sendAsync(request("POST", adminQuiz + "/draft", admin), HttpResponse.BodyHandlers.ofString());
        var second = http.sendAsync(request("POST", adminQuiz + "/draft", admin), HttpResponse.BodyHandlers.ofString());
        var copyResponse = first.get(15, TimeUnit.SECONDS);
        assertThat(copyResponse.statusCode()).isEqualTo(200);
        var copy = json.readTree(copyResponse.body());
        long nextId = copy.path("quiz").path("id").asLong();
        quizVersions.add(nextId);
        var secondCopy = second.get(15, TimeUnit.SECONDS);
        assertThat(secondCopy.statusCode()).isEqualTo(200);
        assertThat(json.readTree(secondCopy.body()).path("quiz").path("id").asLong()).isEqualTo(nextId);
        assertThat(nextId).isNotEqualTo(id);
        assertThat(copy.path("questions")).isEqualTo(get(adminQuiz, admin).path("questions"));
        String updated = quizInput(topicId, "Đề sửa", question.replace("\"A\",", "\"B\","));
        call("PUT", path + "/" + nextId, admin, updated, 200);
        assertThat(ids(get(list, learner))).containsExactly(id);
        call("POST", path + "/" + nextId + "/publish", admin, null, 200);
        assertThat(ids(get(list, learner))).containsExactly(nextId);
        call("GET", publicQuiz, learner, null, 404);
        call("POST", adminQuiz + "/publish", admin, null, 409);
        assertThat(get(adminQuiz, admin).path("questions")).isEqualTo(copy.path("questions"));

        jdbc.update("UPDATE topics SET status = 'HIDDEN' WHERE id = ?", topicId);
        call("GET", list, learner, null, 404);
        call("GET", "/quizzes/" + nextId, learner, null, 404);
        jdbc.update("UPDATE topics SET status = 'PUBLISHED' WHERE id = ?", topicId);
        call("POST", path + "/" + nextId + "/hide", admin, null, 200);
        assertThat(get(list, learner).size()).isZero();
        call("GET", "/quizzes/" + nextId, learner, null, 404);
        call("DELETE", path + "/" + nextId, admin, null, 204);
        call("POST", path + "/" + nextId + "/publish", admin, null, 404);
        assertThat(get(adminQuiz, admin).path("quiz").path("superseded").asBoolean()).isTrue();
        call("DELETE", adminQuiz, admin, null, 204);
        assertThat(ids(get(path + "?topicId=" + topicId, admin))).isEmpty();
        call("POST", "/auth/logout", admin, null, 204);
        call("GET", path, admin, null, 401);
    }

    @Test
    void quizSubmissionGradesOnceAndReplaysOnlyForOwner() throws Exception {
        var owner = learner();
        var other = learner();
        long topicId = topic("PUBLISHED");
        long quizId = new SimpleJdbcInsert(jdbc).withTableName("quizzes").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("topic_id", topicId, "title", "Quiz nộp bài",
                        "status", "HIDDEN", "published_at", LocalDateTime.now())).longValue();
        quizVersions.add(quizId);
        for (int position = 1; position <= 3; position++) {
            jdbc.update("""
                    INSERT INTO quiz_questions (quiz_id, position, prompt, option_a, option_b, option_c, option_d, correct_key)
                    VALUES (?, ?, 'Câu hỏi', 'one', 'two', 'three', 'four', 'A')
                    """, quizId, position);
        }
        var ids = jdbc.queryForList("SELECT id FROM quiz_questions WHERE quiz_id = ? ORDER BY position", Long.class, quizId);
        long first = ids.get(0), second = ids.get(1), third = ids.get(2);
        String path = "/quiz-attempts";
        String history = "/me/attempts?type=QUIZ";
        assertThat(get(history, owner).isEmpty()).isTrue();
        call("GET", history, null, null, 401);
        call("GET", "/me/attempts?type=OTHER", owner, null, 422);
        String attempt = UUID.randomUUID().toString();
        String detail = "/me/attempts/" + attempt + "?type=QUIZ";
        String a = "{\"questionId\":" + first + ",\"selectedKey\":\"A\"}";
        String b = "{\"questionId\":" + second + ",\"selectedKey\":\"B\"}";
        String blank = "{\"questionId\":" + third + ",\"selectedKey\":null}";
        String format = "{\"attemptId\":\"%s\",\"quizId\":%d,\"answers\":[%s]}";
        String body = format.formatted(attempt, quizId, a + "," + b + "," + blank);
        call("POST", path, null, body, 401);
        for (String bad : List.of(a + "," + a + "," + blank, a + "," + blank,
                a + "," + b + "," + blank.replace("null", "\"Z\""),
                a + "," + b + ",{\"questionId\":" + third + "}",
                a + "," + b + "," + blank.replace(Long.toString(third), "9223372036854775807"))) {
            assertValidationError(call("POST", path, owner, format.formatted(attempt, quizId, bad), 422));
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_attempts WHERE quiz_id = ?", Integer.class, quizId))
                .isZero();

        var request = request("POST", path, owner, body);
        var left = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var right = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var response = left.get(15, TimeUnit.SECONDS);
        var duplicate = right.get(15, TimeUnit.SECONDS);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(duplicate.statusCode()).isEqualTo(200);
        var result = json.readTree(response.body());
        assertThat(json.readTree(duplicate.body())).isEqualTo(result);
        assertThat(result.path("score").decimalValue()).isEqualByComparingTo("3.33");
        assertThat(result.path("correctCount").asInt()).isEqualTo(1);
        assertThat(result.path("review").get(2).path("selectedKey").isNull()).isTrue();
        assertThat(result.path("review").get(2).path("isCorrect").isBoolean()).isTrue();
        assertThat(result.path("review").get(2).path("isCorrect").asBoolean()).isFalse();

        String reordered = format.formatted(attempt.toUpperCase(java.util.Locale.ROOT), quizId, blank + "," + b + "," + a);
        assertThat(json.readTree(call("POST", path, owner, reordered, 200).body())).isEqualTo(result);
        String conflict = call("POST", path, owner, body.replace("\"B\"", "\"C\""), 409).body();
        assertThat(json.readTree(conflict).path("code").asString()).isEqualTo("ATTEMPT_CONFLICT");
        call("POST", path, other, body, 404);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_attempts WHERE quiz_id = ?", Integer.class, quizId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_answers WHERE attempt_id = ?", Integer.class, attempt))
                .isEqualTo(3);

        assertThat(get(detail, owner)).isEqualTo(result);
        call("GET", detail, other, null, 404);
        call("GET", "/me/attempts/bad-id?type=QUIZ", owner, null, 422);
        assertThat(get(history, other).isEmpty()).isTrue();
        String next = UUID.randomUUID().toString();
        String shuffledBlank = blank.replace("}", ",\"optionOrder\":\"BCDA\"}");
        String shuffledA = a.replace("}", ",\"optionOrder\":\"DBAC\"}");
        String shuffledB = b.replace("}", ",\"optionOrder\":\"DCBA\"}");
        for (String bad : List.of(shuffledBlank + "," + a + "," + shuffledB,
                shuffledBlank + "," + shuffledA.replace("DBAC", "DAAC") + "," + shuffledB)) {
            assertValidationError(call("POST", path, owner, format.formatted(next, quizId, bad), 422));
        }
        String shuffledBody = format.formatted(next, quizId, shuffledBlank + "," + shuffledA + "," + shuffledB);
        var shuffledResult = json.readTree(call("POST", path, owner, shuffledBody, 200).body());
        assertThat(shuffledResult.path("score").decimalValue()).isEqualByComparingTo("3.33");
        var shuffledReview = shuffledResult.path("review");
        assertThat(shuffledReview.get(0).path("questionId").asLong()).isEqualTo(third);
        assertThat(shuffledReview.get(0).path("optionOrder").asString()).isEqualTo("BCDA");
        assertThat(shuffledReview.get(1).path("questionId").asLong()).isEqualTo(first);
        assertThat(shuffledReview.get(1).path("optionOrder").asString()).isEqualTo("DBAC");
        assertThat(shuffledReview.get(1).path("correctKey").asString()).isEqualTo("A");
        assertThat(shuffledReview.get(1).path("isCorrect").asBoolean()).isTrue();
        assertThat(shuffledReview.get(2).path("questionId").asLong()).isEqualTo(second);
        assertThat(shuffledReview.get(2).path("optionOrder").asString()).isEqualTo("DCBA");
        assertThat(get("/me/attempts/" + next + "?type=QUIZ", owner)).isEqualTo(shuffledResult);
        assertThat(json.readTree(call("POST", path, owner, body.replace(attempt, next), 200).body()))
                .isEqualTo(shuffledResult);
        jdbc.update("UPDATE quiz_attempts SET submitted_at = '2026-01-01 00:00:00' WHERE quiz_id = ?", quizId);
        String all = "/me/attempts?type=ALL";
        long storyId = get("/topics/3/stories", owner).get(0).path("id").asLong();
        var storyAnswers = new ArrayList<String>();
        for (var blankNode : get("/stories/" + storyId + "/test?mode=HARD", owner).path("blanks")) {
            storyAnswers.add("{\"blankId\":" + blankNode.path("blankId").asLong() + ",\"text\":null}");
        }
        String storyAttempt = UUID.randomUUID().toString();
        call("POST", "/story-attempts", owner, """
                {"attemptId":"%s","storyId":%d,"mode":"HARD","answers":[%s]}
                """.formatted(storyAttempt, storyId, String.join(",", storyAnswers)), 200);
        var mixed = get(all, owner);
        assertThat(mixed.size()).isEqualTo(3);
        assertThat(mixed.get(0).path("attemptId").asString()).isEqualTo(storyAttempt);
        assertThat(mixed.get(0).path("mode").asString()).isEqualTo("HARD");
        assertThat(mixed.get(1).path("type").asString()).isEqualTo("QUIZ");
        assertThat(mixed.get(1).path("mode").isNull()).isTrue();
        assertThat(get(all, other).isEmpty()).isTrue();
        call("GET", all, null, null, 401);
        call("GET", "/me/attempts/" + storyAttempt + "?type=STORY", other, null, 404);
        var sameTime = get(history, owner);
        assertThat(sameTime.get(0).path("attemptId").asString()).isEqualTo(attempt.compareTo(next) > 0 ? attempt : next);
        assertThat(sameTime.get(1).path("attemptId").asString()).isEqualTo(attempt.compareTo(next) > 0 ? next : attempt);
        jdbc.update("UPDATE quiz_attempts SET submitted_at = '2026-01-02 00:00:00' WHERE attempt_id = ?", next);
        var latest = get(history, owner);
        assertThat(latest.get(0).path("attemptId").asString()).isEqualTo(next);

        var beforeDeletion = get(detail, owner);
        call("DELETE", "/admin/quizzes/" + quizId, admin(), null, 204);
        call("GET", "/quizzes/" + quizId, owner, null, 404);
        assertThat(get(detail, owner)).isEqualTo(beforeDeletion);
        assertThat(json.readTree(call("POST", path, owner, body, 200).body())).isEqualTo(beforeDeletion);
        String queuedBeforeDeletion = UUID.randomUUID().toString();
        var gradedAfterDeletion = json.readTree(call("POST", path, owner,
                shuffledBody.replace(next, queuedBeforeDeletion), 200).body());
        assertThat(gradedAfterDeletion.path("score").decimalValue()).isEqualByComparingTo("3.33");
        assertThat(gradedAfterDeletion.path("review")).isEqualTo(shuffledReview);
        assertThat(latest.get(1).path("attemptId").asString()).isEqualTo(attempt);
        assertThat(latest.get(0).has("review")).isFalse();
        assertThat(latest.get(0).path("submittedAt").asString()).isEqualTo("2026-01-02T00:00:00Z");

        long replacement = new SimpleJdbcInsert(jdbc).withTableName("quizzes").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("topic_id", topicId, "title", "Đề thay thế",
                        "status", "PUBLISHED", "published_at", LocalDateTime.now(), "replaces_quiz_id", quizId)).longValue();
        quizVersions.add(replacement);
        var historical = get(detail, owner);
        assertThat(historical.path("quizId").asLong()).isEqualTo(quizId);
        assertThat(historical.path("quizTitle").asString()).isEqualTo("Quiz nộp bài");
        assertThat(historical.path("review")).isEqualTo(result.path("review"));
    }

    @Test
    void storyReadingAndTestRespectVisibilityAndSeparateAnswers() throws Exception {
        var learner = learner();
        var list = get("/topics/1/stories", learner);
        assertThat(list.size()).isEqualTo(1);
        long id = list.get(0).path("id").asLong();
        String path = "/stories/" + id;
        assertThat(call("GET", path, null).statusCode()).isEqualTo(401);
        assertThat(get("/topics/2/stories", learner).size()).isZero();
        call("GET", "/topics/91/stories", learner, null, 404);
        call("GET", path + "/test?mode=easy", learner, null, 422);

        var story = get(path, learner);
        String content = story.path("content").asString();
        var keyword = story.path("keywords").get(2);
        assertThat(content.substring(keyword.path("start").asInt(), keyword.path("end").asInt()))
                .isEqualTo("practiced");
        assertThat(keyword.path("vocabularyId").asLong()).isEqualTo(104);
        var hard = get(path + "/test?mode=HARD", learner);
        assertThat(hard.has("wordBank")).isFalse();
        assertThat(hard.path("contentWithBlanks").asString()).contains("she {{3}} saying").doesNotContain("practiced");
        assertThat(hard.path("blanks").get(2).size()).isEqualTo(2);
        assertThat(hard.path("blanks").get(2).path("blankId").asLong()).isEqualTo(keyword.path("blankId").asLong());
        var easy = get(path + "/test?mode=EASY", learner);
        assertThat(easy.path("blanks")).isEqualTo(hard.path("blanks"));
        var bank = new ArrayList<String>();
        easy.path("wordBank").forEach(word -> bank.add(word.asString()));
        assertThat(bank).containsExactlyInAnyOrder("goal", "habit", "practiced", "improve", "confident");

        try {
            jdbc.update("UPDATE stories SET status='HIDDEN' WHERE id=?", id);
            assertThat(get("/topics/1/stories", learner).size()).isZero();
            call("GET", path, learner, null, 404);
            call("GET", path + "/test?mode=HARD", learner, null, 404);
        } finally {
            jdbc.update("UPDATE stories SET status='PUBLISHED' WHERE id=?", id);
        }
    }

    @Test
    void storyAttemptsGradeBothModesAndReplayOnlyForOwner() throws Exception {
        var learner = learner();
        var other = learner();
        String history = "/me/attempts?type=STORY";
        assertThat(get(history, learner).size()).isZero();
        call("GET", history, null, null, 401);
        call("GET", "/me/attempts/invalid?type=STORY", learner, null, 422);
        long story = get("/topics/3/stories", learner).get(0).path("id").asLong();
        var blanks = get("/stories/" + story + "/test?mode=HARD", learner).path("blanks");
        var ids = new ArrayList<Long>();
        blanks.forEach(blank -> ids.add(blank.path("blankId").asLong()));
        String attempt = UUID.randomUUID().toString();
        String submission = """
                {"attemptId":"%s","storyId":%d,"mode":"HARD","answers":[
                {"blankId":%d,"text":null},{"blankId":%d,"text":"  "},{"blankId":%d,"text":"wrong"},
                {"blankId":%d,"text":"ticket"},{"blankId":%d,"text":"wrong"},{"blankId":%d,"text":"  EXPLORED  "}]}
                """.formatted(attempt, story, ids.get(0), ids.get(1), ids.get(2), ids.get(3), ids.get(4), ids.get(5));
        String path = "/story-attempts";
        call("POST", path, null, submission, 401);
        call("POST", path, learner, submission.replace("\"blankId\":" + ids.get(0) + ",", "\"blankId\":9223372036854775807,"), 422);
        call("POST", path, learner, submission.replace("\"blankId\":" + ids.get(0) + ",", "\"blankId\":" + ids.get(1) + ","), 422);
        var request = request("POST", path, learner, submission);
        var first = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var second = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var response = first.get();
        var duplicate = second.get();
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(duplicate.statusCode()).isEqualTo(200);
        assertThat(duplicate.body()).isEqualTo(response.body());
        var result = json.readTree(response.body());
        assertThat(result.path("score").decimalValue()).isEqualByComparingTo("1.67");
        assertThat(result.path("correctCount").asInt()).isEqualTo(1);
        assertThat(result.path("review").get(1).path("submittedText").isNull()).isTrue();
        assertThat(result.path("review").get(3).path("correctText").asString()).isEqualTo("tickets");
        assertThat(result.path("review").get(3).path("isCorrect").asBoolean()).isFalse();
        assertThat(result.path("review").get(5).path("isCorrect").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM story_answers WHERE attempt_id=?", Integer.class, attempt))
                .isEqualTo(6);
        call("POST", path, other, submission, 404);
        call("POST", path, learner, submission.replace("HARD", "EASY"), 409);
        String easyId = UUID.randomUUID().toString();
        String easy = submission.replace(attempt, easyId).replace("HARD", "EASY");
        assertThat(json.readTree(call("POST", path, learner, easy, 200).body()).path("mode").asString()).isEqualTo("EASY");
        jdbc.update("UPDATE story_attempts SET submitted_at='2026-11-13 12:00:00' WHERE attempt_id=?", attempt);
        jdbc.update("UPDATE story_attempts SET submitted_at='2026-11-13 12:01:00' WHERE attempt_id=?", easyId);
        var historyItems = get(history, learner);
        assertThat(historyItems.size()).isEqualTo(2);
        assertThat(historyItems.get(0).path("attemptId").asString()).isEqualTo(easyId);
        assertThat(historyItems.get(0).path("submittedAt").asString()).isEqualTo("2026-11-13T12:01:00Z");
        assertThat(historyItems.get(1).path("attemptId").asString()).isEqualTo(attempt);
        assertThat(get(history, other).size()).isZero();
        String detail = "/me/attempts/" + attempt + "?type=STORY";
        call("GET", detail, other, null, 404);
        String title = historyItems.get(1).path("storyTitle").asString();
        long topic = historyItems.get(1).path("topicId").asLong();
        try {
            jdbc.update("UPDATE stories SET status='HIDDEN' WHERE id=?", story);
            jdbc.update("""
                    INSERT INTO stories(topic_id,replaces_story_id,title,status,body_template,sentence_count)
                    SELECT topic_id,id,'Updated story','PUBLISHED',body_template,sentence_count FROM stories WHERE id=?
                    """, story);
            jdbc.update("""
                    INSERT INTO story_keywords(story_id,topic_id,vocabulary_id,blank_number,answer_form)
                    SELECT s.id,k.topic_id,k.vocabulary_id,k.blank_number,IF(k.blank_number=4,'passes',k.answer_form)
                    FROM story_keywords k JOIN stories s ON s.replaces_story_id=k.story_id WHERE k.story_id=?
                    """, story);
            assertThat(get("/topics/" + topic + "/stories", learner).get(0).path("title").asString()).isEqualTo("Updated story");
            var saved = get(detail, learner);
            assertThat(saved.path("summary").path("storyTitle").asString()).isEqualTo(title);
            assertThat(saved.path("summary").path("score").decimalValue()).isEqualByComparingTo("1.67");
            assertThat(saved.path("review")).isEqualTo(result.path("review"));
            assertThat(call("POST", path, learner, submission, 200).body()).isEqualTo(response.body());
            call("POST", path, learner, submission.replace(attempt, UUID.randomUUID().toString()), 404);
        } finally {
            jdbc.update("DELETE k FROM story_keywords k JOIN stories s ON s.id=k.story_id WHERE s.replaces_story_id=?", story);
            jdbc.update("DELETE FROM stories WHERE replaces_story_id=?", story);
            jdbc.update("UPDATE stories SET status='PUBLISHED' WHERE id=?", story);
        }
    }

    private String quizInput(long topicId, String title, String questions) {
        return """
                {"topicId":%d,"title":"%s","questions":[%s]}
                """.formatted(topicId, title, questions);
    }

    @Test
    void dailyPlanCreationAndFlashcardCompletionAreIdempotent() throws Exception {
        var learner = learner();
        long owner = learner.user().id();
        long quiz = dailyQuiz();
        String today = "/me/daily-plans/today";
        call("POST", today, null, null, 401);
        var first = parallel("POST", today, learner, null);
        var plan = json.readTree(first.getFirst().body());
        long planId = plan.path("id").asLong();
        assertThat(first).allSatisfy(response -> {
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(json.readTree(response.body()).path("id").asLong()).isEqualTo(planId);
        });
        assertThat(plan.path("tasks").size()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM daily_plans WHERE user_id=?", Integer.class, owner)).isEqualTo(1);
        assertThat(plan.path("tasks").get(1).path("targetId").asLong()).isEqualTo(quiz);

        long taskId = plan.path("tasks").get(0).path("id").asLong();
        long topic = plan.path("tasks").get(0).path("targetId").asLong();
        String session = UUID.randomUUID().toString();
        String start = "/me/flashcard-sessions";
        String body = json.writeValueAsString(Map.of("sessionId", session, "topicId", topic));
        var opened = json.readTree(call("POST", start, learner, body, 200).body());
        assertThat(json.readTree(call("POST", start, learner, body, 200).body())).isEqualTo(opened);
        String finish = start + "/" + session + "/completion";
        String reviewed = json.writeValueAsString(Map.of("reviewedVocabularyIds", opened.path("vocabularyIds")));
        call("PUT", finish, learner, "{\"reviewedVocabularyIds\":[999]}", 422);
        call("PUT", finish, learner(), reviewed, 404);
        var completions = parallel("PUT", finish, learner, reviewed);
        assertThat(completions).allSatisfy(response -> assertThat(response.statusCode()).isEqualTo(200));
        assertThat(completions.getFirst().body()).isEqualTo(completions.getLast().body());
        var points = get("/me/point-transactions?limit=1", learner);
        assertThat(points.size()).isEqualTo(1);
        assertThat(points.get(0).path("delta").asInt()).isEqualTo(10);
        assertThat(get("/me/earned-xp", learner).path("earnedXp").asLong()).isEqualTo(10);
        assertThat(get("/me/earned-xp", learner()).path("earnedXp").asLong()).isZero();
        call("GET", "/me/earned-xp", null, null, 401);
        assertThat(plan.path("tasks").get(1).path("topicId").asLong()).isEqualTo(1);
        assertThat(plan.path("tasks").get(1).path("targetTitle").asString()).isNotBlank();
        assertThat(points.get(0).path("sourceId").asLong()).isEqualTo(taskId);
        assertThat(get("/me/point-transactions?beforeId=" + points.get(0).path("id").asLong(), learner).size()).isZero();
    }

    @Test
    void dailyPlanPrefersRecentStudyThenNotebookAndKeepsExistingTasks() throws Exception {
        dailyQuiz();
        var recentLearner = learner();
        var notebookLearner = learner();
        var newLearner = learner();
        for (var account : List.of(recentLearner, notebookLearner)) {
            call("PUT", NOTEBOOK + "/101", account, null, 204);
            call("PUT", NOTEBOOK + "/301", account, null, 204);
            call("PUT", NOTEBOOK + "/302", account, null, 204);
        }
        jdbc.update("""
                INSERT INTO daily_flashcard_sessions (id,user_id,topic_id,vocabulary_ids,completed_at)
                VALUES (?,?,2,'[201]',UTC_TIMESTAMP(3)-INTERVAL 1 MINUTE)
                """, UUID.randomUUID().toString(), recentLearner.user().id());
        jdbc.update("""
                INSERT INTO daily_flashcard_sessions (id,user_id,topic_id,vocabulary_ids,completed_at)
                VALUES (?,?,3,'[301]',NULL)
                """, UUID.randomUUID().toString(), recentLearner.user().id());

        String today = "/me/daily-plans/today";
        var recentPlan = json.readTree(call("POST", today, recentLearner, null, 200).body());
        var notebookPlan = json.readTree(call("POST", today, notebookLearner, null, 200).body());
        var defaultPlan = json.readTree(call("POST", today, newLearner, null, 200).body());
        assertThat(recentPlan.path("difficulty").asString()).isEqualTo("EASY");
        assertThat(recentPlan.path("tasks").get(0).path("topicId").asLong()).isEqualTo(2);
        assertThat(recentPlan.path("tasks").get(1).path("topicId").asLong()).isEqualTo(1);
        assertThat(recentPlan.path("tasks").get(2).path("topicId").asLong()).isEqualTo(3);
        assertThat(notebookPlan.path("tasks").get(0).path("topicId").asLong()).isEqualTo(3);
        assertThat(defaultPlan.path("tasks").get(0).path("topicId").asLong()).isEqualTo(1);
        call("DELETE", NOTEBOOK + "/301", notebookLearner, null, 204);
        call("DELETE", NOTEBOOK + "/302", notebookLearner, null, 204);
        assertThat(json.readTree(call("POST", today, notebookLearner, null, 200).body())).isEqualTo(notebookPlan);
    }

    @Test
    void dailyPlanUpgradePreservesEasyStoryAndRejectsWrongOwnerAndDay() throws Exception {
        var learner = learner();
        dailyQuiz();
        String today = "/me/daily-plans/today";
        var plan = json.readTree(call("POST", today, learner, null, 200).body());
        long id = plan.path("id").asLong();
        var story = plan.path("tasks").get(2);
        long storyId = story.path("targetId").asLong();
        var answers = jdbc.queryForList("SELECT id FROM story_keywords WHERE story_id=?", Long.class, storyId)
                .stream().map(blank -> Map.of("blankId", blank, "text", "sample")).toList();
        String attempt = json.writeValueAsString(Map.of("attemptId", UUID.randomUUID().toString(),
                "storyId", storyId, "mode", "EASY", "answers", answers));
        call("POST", "/story-attempts", learner, attempt, 200);
        call("POST", "/story-attempts", learner, attempt, 200);
        String upgrade = "/me/daily-plans/" + id + "/difficulty";
        String hard = "{\"difficulty\":\"HARD\"}";
        call("PUT", upgrade, learner(), hard, 404);
        var result = json.readTree(call("PUT", upgrade, learner, hard, 200).body());
        assertThat(result.path("tasks").size()).isEqualTo(8);
        assertThat(result.path("requiredSeconds").asInt()).isEqualTo(1800);
        assertThat(result.path("earnedPoints").asInt()).isEqualTo(10);
        assertThat(result.path("tasks").get(2).path("id")).isEqualTo(story.path("id"));
        assertThat(result.path("tasks").get(2).path("completedAt").isString()).isTrue();
        assertThat(result.path("tasks").get(7).path("storyMode").asString()).isEqualTo("HARD");
        assertThat(json.readTree(call("PUT", upgrade, learner, hard, 200).body())).isEqualTo(result);
        call("PUT", upgrade, learner, "{\"difficulty\":\"MEDIUM\"}", 409);
        jdbc.update("UPDATE daily_plans SET plan_date=DATE_SUB(plan_date, INTERVAL 1 DAY) WHERE id=?", id);
        call("PUT", upgrade, learner, hard, 409);
        assertThat(json.readTree(call("POST", today, learner, null, 200).body()).path("id").asLong()).isNotEqualTo(id);
    }

    @Test
    void dailyQuizSubmissionRollsBackOnPointConflictAndRetriesExactlyOnce() throws Exception {
        var learner = learner();
        long owner = learner.user().id();
        long quiz = dailyQuiz();
        String today = "/me/daily-plans/today";
        var plan = json.readTree(call("POST", today, learner, null, 200).body());
        long planId = plan.path("id").asLong();
        long taskId = plan.path("tasks").get(1).path("id").asLong();
        var answers = jdbc.queryForList("SELECT id FROM quiz_questions WHERE quiz_id=?", Long.class, quiz)
                .stream().map(question -> Map.of("questionId", question, "selectedKey", "A")).toList();
        String id = UUID.randomUUID().toString();
        String payload = json.writeValueAsString(Map.of("attemptId", id, "quizId", quiz,
                "answers", answers));

        jdbc.update("""
                INSERT INTO point_transactions (user_id,plan_id,delta,reason,source_type,source_id,event_type,event_id,created_at)
                VALUES (?,?,10,'TASK_COMPLETED','TASK',?,'QUIZ',?,UTC_TIMESTAMP(3))
                """, owner, planId, Long.toString(taskId), UUID.randomUUID().toString());
        call("POST", "/quiz-attempts", learner, payload, 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_attempts WHERE attempt_id=?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM daily_tasks WHERE id=? AND completed_at IS NOT NULL",
                Integer.class, taskId)).isZero();

        jdbc.update("DELETE FROM point_transactions WHERE user_id=?", owner);
        assertThat(parallel("POST", "/quiz-attempts", learner, payload))
                .allSatisfy(response -> assertThat(response.statusCode()).isEqualTo(200));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_attempts WHERE attempt_id=?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE user_id=? AND event_id=?",
                Integer.class, owner, id)).isEqualTo(1);
        assertThat(json.readTree(call("POST", today, learner, null, 200).body()).path("earnedPoints").asInt()).isEqualTo(10);
    }

    @Test
    void dailyCompletionUsesVietnameseMidnightAndUniqueEventAcrossDays() {
        long owner = learner().user().id();
        long quiz = dailyQuiz();
        String original = UUID.randomUUID().toString();
        String next = UUID.randomUUID().toString();
        Instant midnight = Instant.parse("2026-11-14T17:00:00Z");

        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            plans.lockOwner(owner);
            plans.recordCompletion(owner, TaskType.QUIZ, original, quiz, null, midnight.minusMillis(1));
            plans.recordCompletion(owner, TaskType.QUIZ, original, quiz, null, midnight);
            plans.recordCompletion(owner, TaskType.QUIZ, next, quiz, null, midnight);
        });
        assertThat(jdbc.queryForList("""
                SELECT CONCAT(p.plan_date,':',t.event_id) FROM point_transactions t JOIN daily_plans p ON p.id=t.plan_id
                WHERE t.user_id=? ORDER BY p.plan_date
                """, String.class, owner)).containsExactly("2026-11-14:" + original, "2026-11-15:" + next);
    }

    @Test
    void studyHeartbeatsFinishOnlyAfterEnoughTimeAndDoNotCountRetries() throws Exception {
        var learner = learner();
        long owner = learner.user().id();
        dailyQuiz();
        var plan = plans.today(owner);
        Instant at = Instant.now();
        finishTasks(owner, plan, at);

        String sessionPath = "/me/study-sessions";
        var first = UUID.randomUUID();
        String open = json.writeValueAsString(Map.of("sessionId", first));
        var opened = json.readTree(call("POST", sessionPath, learner, open, 200).body());
        assertThat(json.readTree(call("POST", sessionPath, learner, open, 200).body())).isEqualTo(opened);
        assertThat(plans.today(owner).status()).isEqualTo("IN_PROGRESS");
        jdbc.update("UPDATE daily_plans SET active_millis=599000 WHERE id=?", plan.id());
        setHeartbeatAnchor(first, 2);
        String path = sessionPath + "/" + first + "/heartbeats/";
        call("PUT", path + "1", learner(), null, 404);
        call("PUT", path + "2", learner, null, 204);
        assertThat(plans.today(owner).status()).isEqualTo("COMPLETED");
        assertThat(plans.today(owner).earnedPoints()).isEqualTo(35);
        int earnedTime = plans.today(owner).activeSeconds();
        call("PUT", path + "2", learner, null, 204);
        call("PUT", path + "1", learner, null, 204);
        assertThat(plans.today(owner).activeSeconds()).isEqualTo(earnedTime);

        var second = UUID.randomUUID();
        call("POST", sessionPath, learner, json.writeValueAsString(Map.of("sessionId", second)), 200);
        call("POST", sessionPath, learner, open, 200);
        call("PUT", path + "3", learner, null, 409);
        call("PUT", path + "2", learner, null, 204);
        setHeartbeatAnchor(second, 31);
        call("PUT", sessionPath + "/" + second + "/heartbeats/1", learner, null, 204);
        assertThat(plans.today(owner).activeSeconds()).isEqualTo(earnedTime);
    }

    @Test
    void heartbeatSplitsAtVietnameseMidnightAndKeepsMilliseconds() {
        long owner = learner().user().id();
        dailyQuiz();
        UUID id = UUID.randomUUID();
        Instant received = Instant.parse("2026-11-14T17:00:05.125Z");
        Instant start = Instant.parse("2026-11-14T16:59:50.250Z");
        var manager = new TransactionTemplate(transactions);
        var starting = new DailyPlanService(jdbc, Clock.fixed(start, ZoneOffset.UTC), json, freeze,
                new LearningSettings(jdbc, json));
        var receiving = new DailyPlanService(jdbc, Clock.fixed(received, ZoneOffset.UTC), json, freeze,
                new LearningSettings(jdbc, json));
        manager.executeWithoutResult(status -> starting.startStudy(owner, id));
        manager.executeWithoutResult(status -> receiving.heartbeat(owner, id, 1));
        manager.executeWithoutResult(status -> receiving.heartbeat(owner, id, 1));

        assertThat(jdbc.queryForList("""
                SELECT active_millis FROM daily_plans WHERE user_id=? ORDER BY plan_date
                """, Long.class, owner)).containsExactly(9750L, 5125L);
        assertThat(manager.execute(status -> receiving.today(owner)).activeSeconds()).isEqualTo(5);
    }

    @Test
    void streakThresholdsRoundHalfUpAndMissedDayResets() {
        dailyQuiz();
        for (int prior : List.of(0, 6, 13, 29)) {
            long owner = learner().user().id();
            var plan = plans.today(owner);
            // For zero, a completed plan two days back must not continue the streak.
            jdbc.update("""
                    INSERT INTO daily_plans (user_id,plan_date,difficulty,streak_count,completed_at)
                    VALUES (?,?,'EASY',?,UTC_TIMESTAMP(3))
                    """, owner, plan.date().minusDays(prior == 0 ? 2 : 1), Math.max(1, prior));
            jdbc.update("UPDATE daily_plans SET active_millis=600000 WHERE id=?", plan.id());
            finishTasks(owner, plan, Instant.now());
            var completed = plans.today(owner);
            assertThat(completed.streakCount()).isEqualTo(prior + 1);
            assertThat(completed.earnedPoints()).isEqualTo(switch (prior) {
                case 6 -> 42;
                case 13 -> 53;
                case 29 -> 70;
                default -> 35;
            });
        }
    }

    @Test
    void extraCapAndUpgradeKeepOriginalStreakAndExtraOrder() {
        long owner = learner().user().id();
        dailyQuiz();
        var easy = plans.today(owner);
        Instant at = Instant.now();
        jdbc.update("UPDATE daily_plans SET active_millis=1200000 WHERE id=?", easy.id());
        finishTasks(owner, easy, at);
        String extra = UUID.randomUUID().toString();
        completeEvent(owner, extra, at);
        completeEvent(owner, extra, at);
        completeEvent(owner, UUID.randomUUID().toString(), at);
        completeEvent(owner, UUID.randomUUID().toString(), at);
        assertThat(plans.today(owner).earnedPoints()).isEqualTo(52);
        assertThat(plans.points(owner, null, 50).stream().filter(p -> p.reason().equals("EXTRA_STUDY"))
                .map(DailyPlanService.PointTransaction::delta)).containsExactly(7, 10);

        var medium = plans.upgrade(owner, easy.id(), DailyPlanService.Difficulty.MEDIUM);
        assertThat(medium.status()).isEqualTo("IN_PROGRESS");
        completeEvent(owner, UUID.randomUUID().toString(), at);
        assertThat(plans.today(owner).earnedPoints()).isEqualTo(52);
        finishTasks(owner, medium, at);
        assertThat(plans.today(owner).streakCount()).isEqualTo(1);
        assertThat(plans.today(owner).earnedPoints()).isEqualTo(97);
        completeEvent(owner, UUID.randomUUID().toString(), at);
        assertThat(plans.today(owner).earnedPoints()).isEqualTo(102);
        assertThat(plans.points(owner, null, 50).stream().filter(p -> p.reason().equals("PLAN_COMPLETED"))
                .map(DailyPlanService.PointTransaction::delta)).containsExactly(25, 5);
    }

    private void finishTasks(long owner, DailyPlanService.DailyPlan plan, Instant at) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            plans.lockOwner(owner);
            for (var task : plan.tasks()) {
                if (task.completedAt() == null) {
                    plans.recordCompletion(owner, task.type(), UUID.randomUUID().toString(),
                            task.targetId(), task.storyMode(), at);
                }
            }
        });
    }

    private void completeEvent(long owner, String id, Instant at) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            plans.lockOwner(owner);
            plans.recordCompletion(owner, TaskType.FLASHCARD, id, 1, null, at);
        });
    }

    private void setHeartbeatAnchor(UUID session, int secondsAgo) {
        jdbc.update("UPDATE daily_study_sessions SET last_received_at=UTC_TIMESTAMP(3)-INTERVAL ? SECOND WHERE id=?",
                secondsAgo, session.toString());
    }

    private long dailyQuiz() {
        var existing = jdbc.queryForList("""
                SELECT q.id FROM quizzes q JOIN topics t ON t.id=q.topic_id
                WHERE q.status='PUBLISHED' AND t.status='PUBLISHED'
                    AND EXISTS (SELECT 1 FROM quiz_questions x WHERE x.quiz_id=q.id)
                ORDER BY q.id LIMIT 1
                """, Long.class);
        if (!existing.isEmpty()) return existing.getFirst();
        long id = new SimpleJdbcInsert(jdbc).withTableName("quizzes").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("topic_id", 1, "title", "Daily test " + UUID.randomUUID(),
                        "status", "PUBLISHED", "published_at", java.time.LocalDateTime.now(java.time.ZoneOffset.UTC))).longValue();
        quizVersions.add(id);
        jdbc.update("""
                INSERT INTO quiz_questions (quiz_id,position,prompt,option_a,option_b,option_c,option_d,correct_key)
                VALUES (?,1,'Question','A','B','C','D','A')
                """, id);
        return id;
    }

    private List<HttpResponse<String>> parallel(String method, String path, AuthDtos.Session learner, String body) {
        var first = http.sendAsync(request(method, path, learner, body), HttpResponse.BodyHandlers.ofString());
        var second = http.sendAsync(request(method, path, learner, body), HttpResponse.BodyHandlers.ofString());
        return List.of(first.join(), second.join());
    }

    @Test
    void adminStoryListAndPreviewUseMySqlWithoutSaving() throws Exception {
        String path = "/admin/stories";
        var admin = admin();
        var learner = learner();
        call("GET", path, null, null, 401);
        call("GET", path, learner, null, 403);
        call("POST", path + "/preview", learner, storyInput(10, 5), 403);
        var before = get(path, admin);
        assertThat(ids(before)).isNotEmpty();
        assertThat(before.get(0).path("topicName").asString()).isNotBlank();
        assertThat(before.get(0).path("status").asString()).isEqualTo("PUBLISHED");

        for (int count : List.of(10, 15)) {
            var preview = json.readTree(call("POST", path + "/preview", admin, storyInput(count, 5), 200).body());
            assertThat(preview.path("sentenceCount").asInt()).isEqualTo(count);
            assertThat(preview.path("content").asString()).startsWith("They walked home.");
            assertThat(preview.path("template").asString()).startsWith("They {{1}} home.")
                    .contains("They {{5}} home. They walked home.");
            assertThat(preview.path("wordBank").size()).isEqualTo(5);
            assertThat(preview.path("wordBank").get(0).asString()).isEqualTo("walked");
        }
        assertThat(get(path, admin)).isEqualTo(before);
    }

    @Test
    void adminStoryPreviewRejectsInvalidCountsAndKeywordLinks() throws Exception {
        String path = "/admin/stories/preview";
        var admin = admin();
        for (String body : List.of(storyInput(9, 5), storyInput(16, 5), storyInput(10, 4),
                storyInput(10, 5).replace("\"vocabularyId\":101", "\"vocabularyId\":201"),
                storyInput(10, 5).replace("\"vocabularyId\":101", "\"vocabularyId\":9999999"),
                storyInput(10, 5).replace("\"start\":23", "\"start\":5"),
                storyInput(10, 5).replace("\"end\":11", "\"end\":5"),
                storyInput(10, 5).replace("home.", "home {{9}}."),
                storyInput(10, 5).replace("\"topicId\":1", "\"topicId\":9999999"))) {
            assertValidationError(call("POST", path, admin, body, 422));
        }
    }

    @Test
    void adminStoryVersionsKeepPublishedHistoryAndRefreshPendingDailyTask() throws Exception {
        dailyQuiz();
        String path = "/admin/stories";
        var admin = admin();
        var learner = learner();
        assertThat(jdbc.queryForObject("""
                SELECT ever_published FROM stories WHERE title='Ten Minutes a Day' AND replaces_story_id IS NULL
                """, Boolean.class)).isTrue();
        String empty = "{\"topicId\":1,\"title\":\"A walk\",\"content\":\"\",\"keywords\":[]}";
        call("POST", path, learner, empty, 403);
        var created = json.readTree(call("POST", path, admin, empty, 201).body());
        long original = created.path("story").path("id").asLong();
        storyVersions.add(original);
        String current = path + "/" + original;
        assertThat(get(current, admin)).isEqualTo(created);
        call("POST", current + "/publish", admin, null, 422);
        call("POST", current + "/hide", admin, null, 409);
        call("GET", "/stories/" + original, learner, null, 404);
        call("PUT", current, admin, storyInput(10, 5).replace("\"vocabularyId\":101", "\"vocabularyId\":201"), 422);
        assertThat(get(current, admin)).isEqualTo(created);
        call("PUT", current, admin, storyInput(10, 5), 200);
        call("POST", current + "/publish", admin, null, 200);
        var discardedStory = json.readTree(call("POST", current + "/draft", admin, null, 200).body());
        long discardedStoryId = discardedStory.path("story").path("id").asLong();
        storyVersions.add(discardedStoryId);
        String discardedStoryPath = path + "/" + discardedStoryId;
        call("DELETE", discardedStoryPath, learner, null, 403);
        call("DELETE", discardedStoryPath, admin, null, 204);
        call("GET", discardedStoryPath, admin, null, 404);
        assertThat(ids(get("/topics/1/stories", learner))).contains(original);
        call("PUT", current, admin, storyInput(10, 5), 409);

        var exercise = get("/stories/" + original + "/test?mode=HARD", learner);
        var answers = new ArrayList<Map<String, Object>>();
        exercise.path("blanks").forEach(blank -> answers.add(
                Map.of("blankId", blank.path("blankId").asLong(), "text", "walked")));
        String attempt = UUID.randomUUID().toString();
        String submission = json.writeValueAsString(Map.of("attemptId", attempt, "storyId", original,
                "mode", "HARD", "answers", answers));
        var result = json.readTree(call("POST", "/story-attempts", learner, submission, 200).body());
        assertThat(result.path("score").decimalValue()).isEqualByComparingTo("10.00");
        String historyPath = "/me/attempts/" + attempt + "?type=STORY";
        var history = get(historyPath, learner);
        long plan = json.readTree(call("POST", "/me/daily-plans/today", learner, null, 200).body()).path("id").asLong();
        jdbc.update("UPDATE daily_tasks SET target_id=?, completed_at=NULL WHERE plan_id=? AND task_type='STORY'",
                original, plan);

        var pair = parallel("POST", current + "/draft", admin, null);
        assertThat(pair).allMatch(reply -> reply.statusCode() == 200);
        assertThat(pair.getFirst().body()).isEqualTo(pair.getLast().body());
        var copied = json.readTree(pair.getFirst().body());
        long replacement = copied.path("story").path("id").asLong();
        storyVersions.add(replacement);
        assertThat(copied.path("story").path("replacesStoryId").asLong()).isEqualTo(original);
        assertThat(copied.path("keywords")).isEqualTo(get(current, admin).path("keywords"));
        assertThat(ids(get("/topics/1/stories", learner))).contains(original).doesNotContain(replacement);
        String edited = storyInput(10, 5).replace("A walk", "A new walk").replace("walked", "jumped");
        call("PUT", path + "/" + replacement, admin, edited, 200);
        call("POST", path + "/" + replacement + "/publish", admin, null, 200);
        assertThat(ids(get("/topics/1/stories", learner))).contains(replacement).doesNotContain(original);
        call("GET", "/stories/" + original, learner, null, 404);
        call("POST", current + "/publish", admin, null, 409);
        call("POST", current + "/draft", admin, null, 409);
        assertThat(get(historyPath, learner)).isEqualTo(history);
        assertThat(json.readTree(call("POST", "/story-attempts", learner, submission, 200).body())).isEqualTo(result);

        var planAfter = json.readTree(call("POST", "/me/daily-plans/today", learner, null, 200).body());
        for (var task : planAfter.path("tasks")) {
            if (task.path("type").asString().equals("STORY")) {
                assertThat(task.path("targetId").asLong()).isEqualTo(replacement);
            }
        }
        call("POST", path + "/" + replacement + "/hide", admin, null, 200);
        call("GET", "/stories/" + replacement, learner, null, 404);
        var replacementPlan = json.readTree(call("POST", "/me/daily-plans/today", learner, null, 200).body());
        for (var task : replacementPlan.path("tasks")) {
            if (task.path("type").asString().equals("STORY")) {
                long target = task.path("targetId").asLong();
                assertThat(target).isNotIn(original, replacement);
                get("/stories/" + target, learner);
            }
        }
        call("POST", path + "/" + replacement + "/publish", admin, null, 200);
        assertThat(get("/stories/" + replacement, learner).path("title").asString()).isEqualTo("A new walk");
        call("DELETE", path + "/" + replacement, admin, null, 204);
        call("GET", "/stories/" + replacement, learner, null, 404);
        call("GET", path + "/" + replacement, admin, null, 404);
        call("DELETE", current, admin, null, 204);
        assertThat(get(historyPath, learner)).isEqualTo(history);
    }

    @Test
    void adminStoryPublishRejectsPrivateTopicAndVocabulary() throws Exception {
        String path = "/admin/stories";
        var admin = admin();
        long hiddenTopic = topic("HIDDEN");
        long hiddenWord = word(hiddenTopic);
        String privateTopic = storyInput(10, 5).replace("\"topicId\":1", "\"topicId\":" + hiddenTopic)
                .replace("\"vocabularyId\":101", "\"vocabularyId\":" + hiddenWord);
        var created = json.readTree(call("POST", path, admin, privateTopic, 201).body());
        long id = created.path("story").path("id").asLong();
        storyVersions.add(id);
        assertValidationError(call("POST", path + "/" + id + "/publish", admin, null, 422));
        jdbc.update("UPDATE topics SET status='PUBLISHED' WHERE id=?", hiddenTopic);
        jdbc.update("UPDATE vocabulary SET status='HIDDEN' WHERE id=?", hiddenWord);
        assertValidationError(call("POST", path + "/" + id + "/publish", admin, null, 422));
        jdbc.update("UPDATE vocabulary SET status='PUBLISHED' WHERE id=?", hiddenWord);
        call("POST", path + "/" + id + "/publish", admin, null, 200);
    }

    private String storyInput(int sentenceCount, int keywordCount) {
        String sentence = "They walked home. ";
        var keywords = new ArrayList<Map<String, Integer>>();
        for (int i = 0; i < keywordCount; i++) {
            keywords.add(Map.of("start", i * sentence.length() + 5, "end", i * sentence.length() + 11,
                    "vocabularyId", 101));
        }
        return json.writeValueAsString(Map.of("topicId", 1, "title", "A walk",
                "content", sentence.repeat(sentenceCount).stripTrailing(), "keywords", keywords));
    }

    private AuthDtos.Session admin() {
        var session = learner();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", session.user().id());
        return auth.login(new AuthDtos.Login(session.user().email(), PASSWORD));
    }

    private HttpResponse<String> call(String method, String path, AuthDtos.Session session,
                                      String body, int expected) throws Exception {
        var response = http.send(request(method, path, session, body), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(expected);
        return response;
    }

    private void assertValidationError(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(json.readTree(response.body()).path("code").asString()).isEqualTo("VALIDATION_ERROR");
    }

    private AuthDtos.Session learner() {
        String email = "notebook-" + UUID.randomUUID() + "@example.test";
        auth.register(new AuthDtos.Register("Người học kiểm thử", email, PASSWORD));
        users.add(jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email));
        return auth.login(new AuthDtos.Login(email, PASSWORD));
    }

    private long topic(String status) {
        long id = new SimpleJdbcInsert(jdbc).withTableName("topics").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("name", "Chủ đề kiểm thử", "status", status)).longValue();
        topics.add(id);
        return id;
    }

    private long word(long topic) {
        return new SimpleJdbcInsert(jdbc).withTableName("vocabulary").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("topic_id", topic, "word", "sample", "phonetic", "/s/",
                        "meaning_vi", "mẫu", "example_en", "A sample.", "status", "PUBLISHED")).longValue();
    }

    private String vocabularyPath(long topic) {
        return "/topics/" + topic + "/vocabulary";
    }

    private JsonNode get(String path, AuthDtos.Session learner) throws Exception {
        var response = call("GET", path, learner);
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private List<Long> ids(JsonNode array) {
        assertThat(array.isArray()).isTrue();
        var ids = new ArrayList<Long>();
        for (JsonNode row : array) ids.add(row.path("id").asLong());
        return ids;
    }

    private HttpResponse<String> call(String method, String path, AuthDtos.Session learner) throws Exception {
        return http.send(request(method, path, learner), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest request(String method, String path, AuthDtos.Session learner) {
        return request(method, path, learner, null);
    }

    private HttpRequest request(String method, String path, AuthDtos.Session learner, String body) {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(15)).method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (learner != null) request.header("Authorization", "Bearer " + learner.accessToken());
        return request.build();
    }
}
