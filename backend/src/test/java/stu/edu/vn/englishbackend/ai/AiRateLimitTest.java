package stu.edu.vn.englishbackend.ai;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class AiRateLimitTest {
    @Test
    void rollsWindowAndRoundsRetryAfterUp() {
        AtomicLong now = new AtomicLong();
        var limit = new AiRateLimit(now::get);
        limit.reserve(1);
        now.set(Duration.ofSeconds(1).toNanos());
        for (int i = 0; i < 14; i++) limit.reserve(1);
        now.set(Duration.ofMillis(59_999).toNanos());
        assertThat(rejection(limit).response().getHeaders().getFirst("Retry-After")).isEqualTo("1");
        now.set(Duration.ofSeconds(60).toNanos());
        limit.reserve(1);
        assertThat(rejection(limit).response().getHeaders().getFirst("Retry-After")).isEqualTo("1");
        now.set(Duration.ofSeconds(61).toNanos());
        limit.reserve(1);
    }

    private static AiFailure rejection(AiRateLimit limit) {
        return catchThrowableOfType(AiFailure.class, () -> limit.reserve(1));
    }
}
