package com.lab.gateway.security;

import com.lab.common.security.AuthenticatedUser;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Глобальный фильтр Gateway после проверки JWT:
 * <ul>
 *     <li>удаляет присланные клиентом X-User-* (их нельзя подделать снаружи);</li>
 *     <li>добавляет X-User-Id / X-User-Name / X-User-Roles из проверенного токена — для логов и трассировки;</li>
 *     <li>добавляет X-Request-Id для сквозной корреляции запросов.</li>
 * </ul>
 * Заголовок Authorization передаётся дальше без изменений: сервисы проверяют JWT сами.
 */
@Component
public class AuthenticatedUserHeadersFilter implements GlobalFilter, Ordered {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_NAME = "X-User-Name";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String REQUEST_ID = "X-Request-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest stripped = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID);
                    headers.remove(USER_NAME);
                    headers.remove(USER_ROLES);
                    if (!headers.containsKey(REQUEST_ID)) {
                        headers.set(REQUEST_ID, UUID.randomUUID().toString());
                    }
                })
                .build();
        ServerWebExchange base = exchange.mutate().request(stripped).build();
        return base.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(token -> {
                    AuthenticatedUser user = AuthenticatedUser.from(token.getToken());
                    ServerHttpRequest request = base.getRequest().mutate()
                            .headers(headers -> {
                                if (user.id() != null) {
                                    headers.set(USER_ID, String.valueOf(user.id()));
                                }
                                headers.set(USER_NAME, user.username());
                                headers.set(USER_ROLES, String.join(",", user.roles()));
                            })
                            .build();
                    return base.mutate().request(request).build();
                })
                .defaultIfEmpty(base)
                .flatMap(chain::filter);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
