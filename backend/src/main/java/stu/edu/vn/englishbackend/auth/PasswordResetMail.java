package stu.edu.vn.englishbackend.auth;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class PasswordResetMail {
    private final PasswordResetService resets;
    private final ObjectProvider<JavaMailSender> senders;
    private final String from;
    private final ResetMailRelay relay;
    private final ThreadPoolExecutor queue = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8));

    public PasswordResetMail(PasswordResetService resets, ObjectProvider<JavaMailSender> senders,
                             @Value("${auth.reset-from:}") String from, ResetMailRelay relay) {
        this.relay = relay;
        this.resets = resets;
        this.senders = senders;
        this.from = from;
    }

    public void request(String email) {
        var sender = senders.getIfAvailable();
        if (!relay.enabled() && (sender == null || from.isBlank())) {
            throw new AuthFailure(503, "RESET_UNAVAILABLE", "Chức năng gửi mã hiện chưa sẵn sàng. Hãy thử lại sau.");
        }
        try {
            // Known and unknown addresses follow the same HTTP path, without waiting for SMTP.
            queue.execute(() -> {
                try {
                    var delivery = resets.issue(email);
                    if (delivery == null) return;
                    if (relay.enabled()) {
                        relay.send(delivery.email(), delivery.code());
                        return;
                    }
                    var message = new SimpleMailMessage();
                    message.setFrom(from);
                    message.setTo(delivery.email());
                    message.setSubject("Mã đặt lại mật khẩu");
                    message.setText("Mã xác minh: " + delivery.code()
                            + "\nMã có hiệu lực 10 phút. Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.");
                    sender.send(message);
                } catch (RuntimeException error) {
                    LoggerFactory.getLogger(getClass()).warn("Password reset delivery failed: {}",
                            error.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException error) {
            throw new AuthFailure(503, "RESET_UNAVAILABLE", "Chức năng gửi mã đang bận. Hãy thử lại sau.");
        }
    }

    @PreDestroy void close() { queue.shutdownNow(); }
}
