package stu.edu.vn.englishbackend.ai;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Component;

@Component
final class AiRateLimit {
    private static final long SECOND = Duration.ofSeconds(1).toNanos();
    private static final long WINDOW = Duration.ofMinutes(1).toNanos();
    // shortcut: single-process state, use shared storage when running multiple Backend instances.
    private final Map<Long, ArrayDeque<Long>> requests = new HashMap<>();
    private final LongSupplier nanoTime;
    private long lastCleanup;

    AiRateLimit() {
        this(System::nanoTime);
    }

    AiRateLimit(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        this.lastCleanup = nanoTime.getAsLong();
    }

    synchronized void reserve(long userId) {
        long now = nanoTime.getAsLong();
        if (now - lastCleanup >= WINDOW) {
            requests.values().removeIf(times -> now - times.getLast() >= WINDOW);
            lastCleanup = now;
        }
        var times = requests.computeIfAbsent(userId, id -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.getFirst() >= WINDOW) {
            times.removeFirst();
        }
        if (times.size() >= 15) {
            long remaining = WINDOW - (now - times.getFirst());
            long seconds = Math.ceilDiv(remaining, SECOND);
            throw new AiFailure(429, "AI_RATE_LIMITED", "Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau.", seconds);
        }
        times.addLast(now);
    }
}
