package com.lab.common.security;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Выпускает подписанные JWT (HS256): пользовательские — в auth-service после проверки пароля,
 * сервисные — в любом сервисе для вызовов {@code /internal/**} других сервисов.
 */
public class TokenIssuer {

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final Clock clock;

    public TokenIssuer(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedToken issueUserToken(long userId, String username, Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("Пользователь без ролей не может получить токен");
        }
        if (roles.contains(SecurityClaims.ROLE_SERVICE)) {
            throw new IllegalArgumentException("Роль SERVICE не выдаётся пользователям");
        }
        return issue(username, SecurityClaims.TYPE_USER, userId, List.copyOf(roles), properties.accessTokenTtl());
    }

    public IssuedToken issueServiceToken(String serviceName) {
        return issue("service:" + serviceName, SecurityClaims.TYPE_SERVICE, null,
                List.of(SecurityClaims.ROLE_SERVICE), properties.serviceTokenTtl());
    }

    private IssuedToken issue(String subject, String type, Long userId, List<String> roles, Duration ttl) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(subject)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(SecurityClaims.TOKEN_TYPE, type)
                .claim(SecurityClaims.ROLES, roles);
        if (userId != null) {
            claims.claim(SecurityClaims.USER_ID, userId);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedToken(value, expiresAt, ttl.toSeconds());
    }

    /**
     * @param value     сам токен
     * @param expiresAt момент истечения
     * @param expiresIn время жизни в секундах (поле expires_in из RFC 6749)
     */
    public record IssuedToken(String value, Instant expiresAt, long expiresIn) {
    }
}
