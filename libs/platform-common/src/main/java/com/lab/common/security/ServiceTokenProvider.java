package com.lab.common.security;

import java.time.Clock;
import java.time.Duration;

/**
 * Кэширует сервисный токен и перевыпускает его незадолго до истечения.
 * Используется Feign-интерсептором и WebClient-фильтром при вызовах {@code /internal/**}.
 */
public class ServiceTokenProvider {

    private static final Duration REFRESH_BEFORE_EXPIRY = Duration.ofSeconds(30);

    private final TokenIssuer issuer;
    private final String serviceName;
    private final Clock clock;
    private TokenIssuer.IssuedToken current;

    public ServiceTokenProvider(TokenIssuer issuer, String serviceName, Clock clock) {
        this.issuer = issuer;
        this.serviceName = serviceName;
        this.clock = clock;
    }

    public synchronized String token() {
        if (current == null || clock.instant().plus(REFRESH_BEFORE_EXPIRY).isAfter(current.expiresAt())) {
            current = issuer.issueServiceToken(serviceName);
        }
        return current.value();
    }

    public String authorizationHeader() {
        return "Bearer " + token();
    }
}
