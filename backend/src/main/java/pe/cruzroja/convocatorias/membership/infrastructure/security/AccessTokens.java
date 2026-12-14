package pe.cruzroja.convocatorias.membership.infrastructure.security;

import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class AccessTokens {
    private final JwtEncoder encoder;
    private final String issuer;
    private final long lifetimeSeconds;

    public AccessTokens(
            JwtEncoder encoder,
            @Value("${security.jwt.issuer:convocatorias}") String issuer,
            @Value("${security.jwt.lifetime-seconds:900}") long lifetimeSeconds) {
        if (lifetimeSeconds < 60 || lifetimeSeconds > 3600) {
            throw new IllegalArgumentException(
                    "La duración JWT debe estar entre 60 y 3600 segundos.");
        }
        this.encoder = encoder;
        this.issuer = issuer;
        this.lifetimeSeconds = lifetimeSeconds;
    }

    public record IssuedToken(String value, long expiresIn) {}

    public IssuedToken issue(AuthenticatedUser user) {
        var now = Instant.now();
        var claims =
                JwtClaimsSet.builder()
                        .issuer(issuer)
                        .subject(user.id().toString())
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(lifetimeSeconds))
                        .build();
        var token =
                encoder.encode(
                        JwtEncoderParameters.from(
                                JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return new IssuedToken(token.getTokenValue(), lifetimeSeconds);
    }
}
