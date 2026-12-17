package stu.edu.vn.englishbackend.auth;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class ResetMailRelay {
    private final URI endpoint;
    private final String secret;

    ResetMailRelay(@Value("${RESET_MAIL_URL:}") String url, @Value("${RESET_MAIL_SECRET:}") String secret) {
        endpoint = url.isBlank() ? null : URI.create(url);
        this.secret = secret;
        if (endpoint != null && (!url.matches("https://script\\.google\\.com/macros/s/[a-zA-Z0-9_-]+/exec")
                || secret.length() < 32)) throw new IllegalArgumentException("Invalid reset mail configuration");
    }

    boolean enabled() { return endpoint != null; }

    void send(String email, String code) {
        try {
            var utf8 = StandardCharsets.UTF_8;
            var payload = System.currentTimeMillis() + "|" + UUID.randomUUID() + "|" + email + "|" + code;
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(utf8), "HmacSHA256"));
            var signature = Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(utf8)));
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "text/plain; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(payload + "|" + signature)).build();
            try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
                var result = http.send(request, HttpResponse.BodyHandlers.ofString());
                // Follow the ContentService redirect without forwarding the signed request.
                if (result.statusCode() == 302 || result.statusCode() == 303) {
                    var target = URI.create(result.headers().firstValue("Location").orElseThrow());
                    if (!"https".equals(target.getScheme()) || !"script.googleusercontent.com".equals(target.getHost()))
                        throw new IllegalStateException();
                    result = http.send(HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(10)).GET().build(),
                            HttpResponse.BodyHandlers.ofString());
                }
                if (result.statusCode() != 200 || !"OK".equals(result.body().strip()))
                    throw new IllegalStateException();
            }
        } catch (Exception failure) {
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Mail relay failed");
        }
    }
}
