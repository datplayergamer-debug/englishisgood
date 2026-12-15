package stu.edu.vn.englishbackend.items;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import stu.edu.vn.englishbackend.daily.DailyPlanService;
import stu.edu.vn.englishbackend.settings.LearningSettings;

@Service
public class ItemShopService {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final DailyPlanService plans;
    private final StreakFreezeService freeze;
    private final LearningSettings settings;

    public ItemShopService(JdbcTemplate jdbc, Clock clock, DailyPlanService plans, StreakFreezeService freeze, LearningSettings settings) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.plans = plans;
        this.freeze = freeze;
        this.settings = settings;
    }

    @Transactional
    public Stock current(long owner) {
        plans.lockOwner(owner);
        freeze.settleClosedDays(owner, clock.instant());
        return stock(owner);
    }

    @Transactional
    public Stock buy(long owner, UUID purchaseId, Integer expectedPrice) {
        plans.lockOwner(owner);
        var now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        freeze.settleClosedDays(owner, now);
        var stock = stock(owner);
        String source = purchaseId.toString();
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM point_transactions WHERE user_id=?
                    AND reason='ITEM_PURCHASE' AND source_type='STREAK_FREEZE' AND source_id=?)
                """, Boolean.class, owner, source))) return stock;
        if (!stock.available()) throw new PurchaseRejected("ITEM_UNAVAILABLE", "Thẻ đang tạm ngừng mở bán.");
        if (expectedPrice != null && stock.price() != expectedPrice) {
            throw new PurchaseRejected("ITEM_PRICE_CHANGED", "Giá thẻ đã thay đổi. Tải lại để xem giá mới.");
        }
        if (stock.quantity() >= stock.capacity()) {
            throw new PurchaseRejected("ITEM_LIMIT", "Bạn đã đạt giới hạn sở hữu thẻ.");
        }
        if (stock.balance() < stock.price()) {
            throw new PurchaseRejected("INSUFFICIENT_POINTS", "Bạn chưa có đủ điểm để đổi thẻ.");
        }
        jdbc.update("""
                INSERT INTO point_transactions (user_id,delta,reason,source_type,source_id,created_at)
                VALUES (?,?,'ITEM_PURCHASE','STREAK_FREEZE',?,?)
                """, owner, -stock.price(), source, LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        return new Stock(stock.balance() - stock.price(), stock.quantity() + 1, stock.price(), stock.capacity(), stock.available());
    }

    private Stock stock(long owner) {
        long balance = jdbc.queryForObject("SELECT COALESCE(SUM(delta),0) FROM point_transactions WHERE user_id=?",
                Long.class, owner);
        var item = settings.current().settings().item();
        return new Stock(balance, freeze.quantity(owner), item.price(), item.capacity(), item.available());
    }

    static final class PurchaseRejected extends RuntimeException {
        final String code;

        PurchaseRejected(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    public record Stock(long balance, int quantity, int price, int capacity, boolean available) {}
}
