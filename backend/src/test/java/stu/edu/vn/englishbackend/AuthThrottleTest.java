package stu.edu.vn.englishbackend;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import stu.edu.vn.englishbackend.auth.*;
import static org.assertj.core.api.Assertions.*;
class AuthThrottleTest {
    @Test void limitsConcurrentAttemptsAndSeparatesClients() throws Exception {
        var throttle=new AuthThrottle(Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
        AtomicInteger accepted=new AtomicInteger();
        try (var threads=Executors.newFixedThreadPool(8)) {
            for(int i=0;i<30;i++) threads.submit(() -> { try { throttle.check("client",10);accepted.incrementAndGet(); } catch(AuthFailure ignored) {} });
            threads.shutdown();assertThat(threads.awaitTermination(10,TimeUnit.SECONDS)).isTrue();
        }
        assertThat(accepted.get()).isEqualTo(10);
        assertThatCode(() -> throttle.check("other",10)).doesNotThrowAnyException();
    }
}
