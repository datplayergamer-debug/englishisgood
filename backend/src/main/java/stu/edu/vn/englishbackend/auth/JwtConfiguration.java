package stu.edu.vn.englishbackend.auth;

import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@io.swagger.v3.oas.annotations.security.SecurityScheme(name="bearerAuth",type=io.swagger.v3.oas.annotations.enums.SecuritySchemeType.HTTP,scheme="bearer",bearerFormat="JWT")
@Configuration
public class JwtConfiguration {
    @Bean Clock authClock() { return Clock.systemUTC(); }
    @Bean SecretKey jwtKey(@Value("${auth.jwt-secret:}") String encoded) {
        byte[] bytes;
        try { bytes = Base64.getDecoder().decode(encoded); }
        catch (IllegalArgumentException ex) { throw new IllegalStateException("Cần khóa JWT Base64 hợp lệ ngoài Git."); }
        if (bytes.length < 32) throw new IllegalStateException("Cần khóa JWT ngẫu nhiên ít nhất 32 byte ngoài Git.");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
    @Bean JwtEncoder jwtEncoder(SecretKey key) { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }
    @Bean JwtDecoder jwtDecoder(SecretKey key, Clock clock,
                               @Value("${auth.issuer}") String issuer, @Value("${auth.audience}") String audience) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var time = new JwtTimestampValidator(Duration.ofSeconds(5));
        time.setClock(clock);
        OAuth2TokenValidator<Jwt> audiences = jwt -> jwt.getExpiresAt()!=null && jwt.getIssuedAt()!=null && jwt.getAudience()!=null && jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(time, new JwtIssuerValidator(issuer), audiences));
        return decoder;
    }
}
