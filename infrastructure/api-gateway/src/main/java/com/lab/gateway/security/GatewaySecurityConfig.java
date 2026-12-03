package com.lab.gateway.security;

import com.lab.common.security.JwtSupport;
import com.lab.common.security.ReactiveSecurityErrors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;


/**
 * JWT-фильтр на входе в систему. Gateway — первая линия обороны:
 * <ul>
 *     <li>без валидного JWT пропускает только вход, Swagger и health;</li>
 *     <li>{@code /internal/**} снаружи недоступен никому (только сервис-сервис внутри сети);</li>
 *     <li>сами сервисы проверяют JWT повторно (zero trust) и применяют ролевые правила.</li>
 * </ul>
 */
@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    @Bean
    SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(ex -> ex
                        .pathMatchers("/internal/**", "/*/internal/**").denyAll()
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .pathMatchers("/", "/swagger-ui", "/swagger-ui/**", "/swagger-ui.html", "/webjars/**",
                                "/v3/api-docs/**", "/docs/**", "/actuator/health/**", "/actuator/info").permitAll()
                        .pathMatchers("/actuator/**").hasRole("SUPERVISOR")
                        .pathMatchers("/api/**").authenticated()
                        .anyExchange().denyAll())
                .oauth2ResourceServer(o -> o
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(JwtSupport.reactiveAuthenticationConverter()))
                        .authenticationEntryPoint(unauthorized())
                        .accessDeniedHandler(forbidden()))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized()).accessDeniedHandler(forbidden()))
                .build();
    }

    private static ServerAuthenticationEntryPoint unauthorized() {
        return ReactiveSecurityErrors.unauthorized();
    }

    private static ServerAccessDeniedHandler forbidden() {
        return (exchange, ex) -> ReactiveSecurityErrors.write(exchange, HttpStatus.FORBIDDEN, "Доступ запрещён");
    }
}
