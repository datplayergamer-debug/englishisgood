package stu.edu.vn.englishbackend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import stu.edu.vn.englishbackend.user.User;
import stu.edu.vn.englishbackend.user.UserRepository;

@Service
public class PasswordResetService {
    private final UserRepository users;
    private final AuthService auth;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserRepository users, AuthService auth, JdbcTemplate jdbc, Clock clock,
                                @Value("${auth.reset-pepper:${auth.jwt-secret}}") String pepper) {
        this.users = users;
        this.auth = auth;
        this.jdbc = jdbc;
        this.clock = clock;
        byte[] bytes = Base64.getDecoder().decode(pepper);
        if (bytes.length < 32) throw new IllegalArgumentException("Reset pepper cần ít nhất 32 byte.");
        key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Transactional
    public Delivery issue(String email) {
        User user = lockLearner(email);
        if (user == null) return null;
        Instant now = now();
        Reset prior = load(user.getId());
        if (prior != null && now.isBefore(prior.sent().plusSeconds(60))) return null;
        String challenge = UUID.randomUUID().toString();
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        jdbc.update("""
                INSERT INTO password_reset_tokens(user_id,challenge_id,code_hash,version,sent_at,expires_at)
                VALUES (?,?,?,?,?,?) AS incoming
                ON DUPLICATE KEY UPDATE challenge_id=incoming.challenge_id,code_hash=incoming.code_hash,
                    version=incoming.version,sent_at=incoming.sent_at,expires_at=incoming.expires_at,
                    attempts=0,proof_hash=NULL,used_at=NULL
                """, user.getId(), challenge, digest(challenge, code), user.getTokenVersion(),
                utc(now), utc(now.plusSeconds(600)));
        return new Delivery(user.getEmail(), code);
    }

    @Transactional(noRollbackFor = AuthFailure.class)
    public String verify(String email, String code) {
        User user = lockLearner(email);
        Reset reset = active(user);
        if (reset.proofHash() != null || reset.attempts() >= 5) throw invalid();
        if (!same(reset.codeHash(), digest(reset.challenge(), code))) {
            jdbc.update("UPDATE password_reset_tokens SET attempts=attempts+1 WHERE user_id=?", user.getId());
            throw invalid();
        }
        byte[] proof = new byte[32];
        random.nextBytes(proof);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(proof);
        jdbc.update("UPDATE password_reset_tokens SET proof_hash=? WHERE user_id=?",
                AuthService.hash(token), user.getId());
        return token;
    }

    @Transactional
    public void complete(String email, String proof, String password) {
        User user = lockLearner(email);
        Reset reset = active(user);
        if (reset.proofHash() == null || !same(reset.proofHash(), AuthService.hash(proof))) throw invalid();
        auth.replacePassword(user, password);
        jdbc.update("UPDATE password_reset_tokens SET used_at=? WHERE user_id=?", utc(now()), user.getId());
    }

    private User lockLearner(String email) {
        return jdbc.queryForList("SELECT id FROM users WHERE email=? AND role='USER'", Long.class, email)
                .stream().findFirst().flatMap(users::lockById).filter(user -> "USER".equals(user.getRole())).orElse(null);
    }

    private Reset active(User user) {
        if (user == null) throw invalid();
        Reset reset = load(user.getId());
        if (reset == null || reset.used() || reset.version() != user.getTokenVersion()
                || !now().isBefore(reset.expiry())) throw invalid();
        return reset;
    }

    private Reset load(long owner) {
        return jdbc.query("""
                SELECT challenge_id,code_hash,proof_hash,version,sent_at,expires_at,attempts,used_at
                FROM password_reset_tokens WHERE user_id=? FOR UPDATE
                """, (rs, index) -> new Reset(rs.getString("challenge_id"), rs.getString("code_hash"),
                rs.getString("proof_hash"), rs.getLong("version"), instant(rs.getObject("sent_at", LocalDateTime.class)),
                instant(rs.getObject("expires_at", LocalDateTime.class)), rs.getInt("attempts"),
                rs.getObject("used_at") != null), owner).stream().findFirst().orElse(null);
    }

    private String digest(String challenge, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(("password-reset:" + challenge + ":" + code)
                    .getBytes(StandardCharsets.US_ASCII)));
        } catch (java.security.GeneralSecurityException error) {
            throw new IllegalStateException("Không thể kiểm tra mã đặt lại.");
        }
    }

    private static boolean same(String first, String second) {
        return MessageDigest.isEqual(first.getBytes(StandardCharsets.US_ASCII),
                second.getBytes(StandardCharsets.US_ASCII));
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MILLIS); }
    private static LocalDateTime utc(Instant at) { return LocalDateTime.ofInstant(at, ZoneOffset.UTC); }
    private static Instant instant(LocalDateTime utc) { return utc.toInstant(ZoneOffset.UTC); }
    private static AuthFailure invalid() {
        return new AuthFailure(422, "RESET_INVALID", "Mã hoặc phiên đặt lại không còn hợp lệ. Hãy thử lại hoặc gửi mã mới.");
    }

    public record Delivery(String email, String code) {}
    private record Reset(String challenge, String codeHash, String proofHash, long version,
                         Instant sent, Instant expiry, int attempts, boolean used) {}
}
