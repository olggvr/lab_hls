package com.lab.assignment.security;

import com.lab.common.security.JwtSupport;
import com.lab.common.security.ReactiveSecurityErrors;
import com.lab.common.security.SecurityClaims;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * Reactive resource server: проверка JWT на каждом запросе, без сессий.
 * URL-правила — грубые; правила «чьи данные можно видеть» — в сервисах и {@code @PreAuthorize}.
 */
@Configuration
@EnableWebFluxSecurity
@EnableReactiveMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(ex -> ex
                        .pathMatchers("/internal/**").hasRole(SecurityClaims.ROLE_SERVICE)
                        .pathMatchers("/swagger-ui/**", "/swagger-ui.html", "/webjars/**", "/v3/api-docs/**",
                                "/actuator/health/**", "/actuator/info").permitAll()
                        .pathMatchers("/actuator/**").hasRole("SUPERVISOR")
                        .pathMatchers("/api/**").authenticated()
                        .anyExchange().denyAll())
                .oauth2ResourceServer(o -> o
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(JwtSupport.reactiveAuthenticationConverter()))
                        .authenticationEntryPoint(ReactiveSecurityErrors.unauthorized())
                        .accessDeniedHandler(ReactiveSecurityErrors.forbidden()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(ReactiveSecurityErrors.unauthorized())
                        .accessDeniedHandler(ReactiveSecurityErrors.forbidden()))
                .build();
    }
}
