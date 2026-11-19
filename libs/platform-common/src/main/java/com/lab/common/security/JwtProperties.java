package com.lab.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Настройки JWT, общие для всех сервисов. Значения приходят из Config Server
 * ({@code config-repo/common/application.yml}), секрет — из переменной окружения {@code JWT_SECRET}.
 *
 * @param secret          общий ключ HMAC-SHA256 (не короче 32 байт)
 * @param issuer          значение claim {@code iss}; токены чужого издателя отклоняются
 * @param accessTokenTtl  время жизни пользовательского access-токена
 * @param serviceTokenTtl время жизни сервисного токена для вызовов {@code /internal/**}
 */
@ConfigurationProperties("app.security.jwt")
public record JwtProperties(String secret, String issuer, Duration accessTokenTtl, Duration serviceTokenTtl) {

    public static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.security.jwt.secret (JWT_SECRET) должен быть не короче "
                    + MIN_SECRET_BYTES + " байт");
        }
        issuer = issuer == null || issuer.isBlank() ? "school-auth" : issuer;
        accessTokenTtl = accessTokenTtl == null ? Duration.ofMinutes(30) : accessTokenTtl;
        serviceTokenTtl = serviceTokenTtl == null ? Duration.ofMinutes(5) : serviceTokenTtl;
    }
}
