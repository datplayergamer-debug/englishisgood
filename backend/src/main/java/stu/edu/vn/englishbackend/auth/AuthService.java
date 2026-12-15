package stu.edu.vn.englishbackend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import stu.edu.vn.englishbackend.user.*;
import static stu.edu.vn.englishbackend.auth.AuthDtos.*;

@Service
public class AuthService {
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final JwtEncoder encoder;
    private final Clock clock;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash = passwords.encode("constant-time-unknown-user-check");
    private final String issuer, audience;
    private final long accessSeconds, refreshSeconds;

    public AuthService(UserRepository users, JdbcTemplate jdbc, JwtEncoder encoder, Clock clock,
                       @Value("${auth.issuer}") String issuer, @Value("${auth.audience}") String audience,
                       @Value("${auth.access-seconds:3600}") long accessSeconds,
                       @Value("${auth.refresh-seconds:2592000}") long refreshSeconds) {
        this.users=users; this.jdbc=jdbc; this.encoder=encoder; this.clock=clock;
        this.issuer=issuer; this.audience=audience;
        if (accessSeconds < 1 || refreshSeconds < accessSeconds) throw new IllegalArgumentException("Thời hạn token không hợp lệ.");
        this.accessSeconds=accessSeconds; this.refreshSeconds=refreshSeconds;
    }

    @Transactional
    public void register(Register input) {
        passwordBytes(input.password());
        if (users.findByEmail(input.email()).isPresent()) throw new AuthFailure(409,"EMAIL_EXISTS","Email đã được đăng ký.");
        users.saveAndFlush(new User(input.email(),passwords.encode(input.password()),input.displayName(),"USER"));
    }

    @Transactional
    public Session login(Login input) {
        passwordBytes(input.password());
        User user = users.findByEmail(input.email()).orElse(null);
        boolean correct = passwords.matches(input.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !correct) throw new AuthFailure(401,"INVALID_CREDENTIALS","Email hoặc mật khẩu không đúng.");
        user = users.lockById(user.getId()).orElseThrow(AuthFailure::unauthorized);
        // Recheck after the lock in case another request changed the password.
        if (!passwords.matches(input.password(),user.getPasswordHash())) throw AuthFailure.unauthorized();
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id=? AND expires_at < ?",user.getId(),ts(clock.instant()));
        return issue(user,clock.instant().plusSeconds(refreshSeconds));
    }

    @Transactional(noRollbackFor=AuthFailure.class)
    public Session refresh(String token) {
        String hash=hash(token);
        var owners=jdbc.queryForList("SELECT user_id FROM refresh_tokens WHERE token_hash=?",Long.class,hash);
        if (owners.isEmpty()) throw AuthFailure.unauthorized();
        User user=users.lockById(owners.getFirst()).orElseThrow(AuthFailure::unauthorized);
        var rows=jdbc.query("SELECT token_version,expires_at,consumed_at,revoked_at FROM refresh_tokens WHERE token_hash=? FOR UPDATE",
                (rs,index) -> new RefreshRow(rs.getLong("token_version"),rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("consumed_at")!=null,rs.getTimestamp("revoked_at")!=null),hash);
        if (rows.isEmpty()) throw AuthFailure.unauthorized();
        var row=rows.getFirst();
        Instant expires=row.expires();
        if (row.revoked() || !expires.isAfter(clock.instant())
                || row.version()!=user.getTokenVersion()) throw AuthFailure.unauthorized();
        if (row.consumed()) {
            revoke(user);
            users.flush();
            throw AuthFailure.unauthorized();
        }
        jdbc.update("UPDATE refresh_tokens SET consumed_at=? WHERE token_hash=?",ts(clock.instant()),hash);
        return issue(user,expires);
    }

    @Transactional(readOnly=true)
    public Profile me(long id) { return Profile.of(users.findById(id).orElseThrow(AuthFailure::unauthorized)); }

    @Transactional
    public Profile updateProfile(long id, ProfileUpdate input) {
        byte[] avatar = input.avatarJpeg() == null ? null : AvatarImage.read(input.avatarJpeg());
        User user = users.lockById(id).orElseThrow(AuthFailure::unauthorized);
        if (avatar != null) {
            jdbc.update("""
                    INSERT INTO user_avatars (user_id, jpeg) VALUES (?, ?) AS replacement
                    ON DUPLICATE KEY UPDATE jpeg = replacement.jpeg
                    """, id, avatar);
            user.setAvatarUrl("/api/v1/me/avatar");
        }
        user.rename(input.displayName());
        return Profile.of(user);
    }

    @Transactional(readOnly=true)
    public Avatar avatar(long id) {
        return jdbc.query("SELECT jpeg FROM user_avatars WHERE user_id = ?",
                (row, index) -> new Avatar(java.util.Base64.getEncoder().encodeToString(row.getBytes("jpeg"))), id)
                .stream().findFirst().orElseThrow(() ->
                        new AuthFailure(404, "AVATAR_NOT_FOUND", "Tài khoản chưa có ảnh đại diện."));
    }

    @Transactional
    public void password(long id,Password input) {
        passwordBytes(input.currentPassword()); passwordBytes(input.newPassword());
        User user=users.lockById(id).orElseThrow(AuthFailure::unauthorized);
        if (!passwords.matches(input.currentPassword(),user.getPasswordHash()))
            throw new AuthFailure(422,"CURRENT_PASSWORD_INVALID","Mật khẩu hiện tại không đúng.");
        replacePassword(user, input.newPassword());
    }

    @Transactional
    public void logout(long id) { revoke(users.lockById(id).orElseThrow(AuthFailure::unauthorized)); }

    void replacePassword(User user, String password) {
        passwordBytes(password);
        user.changePassword(passwords.encode(password));
        revoke(user);
    }

    private void revoke(User user) {
        user.revokeSessions();
        jdbc.update("UPDATE refresh_tokens SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL",ts(clock.instant()),user.getId());
    }

    private Session issue(User user,Instant refreshExpiry) {
        refreshExpiry=refreshExpiry.truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        Instant now=clock.instant();
        Instant expiry=now.plusSeconds(accessSeconds);
        if (expiry.isAfter(refreshExpiry)) expiry=refreshExpiry;
        var claims=JwtClaimsSet.builder().issuer(issuer).audience(java.util.List.of(audience))
                .subject(user.getId().toString()).issuedAt(now).expiresAt(expiry)
                .claim("ver",user.getTokenVersion()).build();
        String jwt=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        byte[] bytes=new byte[32];random.nextBytes(bytes);
        String refresh=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO refresh_tokens(user_id,token_hash,token_version,expires_at,created_at) VALUES (?,?,?,?,?)",
                user.getId(),hash(refresh),user.getTokenVersion(),ts(refreshExpiry),ts(now));
        return new Session(jwt,"Bearer",expiry,refresh,refreshExpiry,Profile.of(user));
    }

    private record RefreshRow(long version,Instant expires,boolean consumed,boolean revoked) {}

    private static Timestamp ts(Instant value) { return Timestamp.from(value); }
    private static void passwordBytes(String value) {
        if (value.getBytes(StandardCharsets.UTF_8).length>72) throw new AuthFailure(422,"VALIDATION_ERROR","Mật khẩu tối đa 72 byte UTF-8.");
    }
    public static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 không khả dụng."); }
    }
}
