package stu.edu.vn.englishbackend.auth;

import java.time.Clock;
import java.util.LinkedHashMap;
import org.springframework.stereotype.Component;

@Component
public class AuthThrottle {
    private final Clock clock;
    private final LinkedHashMap<String, Bucket> buckets = new LinkedHashMap<>();
    public AuthThrottle(Clock clock) { this.clock = clock; }
    // shortcut: một tiến trình local, dùng kho giới hạn chung khi triển khai nhiều Server.
    public synchronized void check(String key, int limit) {
        long now = clock.millis();
        buckets.values().removeIf(bucket -> now - bucket.started >= 60_000);
        Bucket bucket = buckets.get(key);
        if (bucket == null) {
            if (buckets.size() >= 2048) throw limited();
            bucket = new Bucket(now);
            buckets.put(key, bucket);
        }
        if (++bucket.count > limit) throw limited();
    }
    private AuthFailure limited() { return new AuthFailure(429, "RATE_LIMITED", "Bạn thử quá nhiều lần. Vui lòng đợi một phút."); }
    private static final class Bucket {
        final long started;
        int count;
        Bucket(long started) { this.started = started; }
    }
}
