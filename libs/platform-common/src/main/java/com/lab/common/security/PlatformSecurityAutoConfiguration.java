package com.lab.common.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.security.oauth2.resource.reactive.ReactiveOAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Clock;

/**
 * Автоконфигурация безопасности, общая для всех сервисов:
 * <ul>
 *     <li>{@link JwtDecoder}/{@link ReactiveJwtDecoder} — проверка входящих токенов;</li>
 *     <li>{@link TokenIssuer} и {@link ServiceTokenProvider} — выпуск токенов;</li>
 *     <li>Feign-интерсептор и WebClient-фильтр, добавляющие сервисный токен к вызовам {@code /internal/**}.</li>
 * </ul>
 * Правила доступа (SecurityFilterChain) каждый сервис описывает сам.
 */
@AutoConfiguration(before = {
        OAuth2ResourceServerAutoConfiguration.class,
        ReactiveOAuth2ResourceServerAutoConfiguration.class})
@EnableConfigurationProperties(JwtProperties.class)
public class PlatformSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock platformClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean
    JwtEncoder platformJwtEncoder(JwtProperties properties) {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(JwtSupport.secretKey(properties)));
    }

    @Bean
    @ConditionalOnMissingBean
    TokenIssuer tokenIssuer(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        return new TokenIssuer(encoder, properties, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    ServiceTokenProvider serviceTokenProvider(TokenIssuer issuer, Clock clock,
                                              @Value("${spring.application.name:unknown-service}") String name) {
        return new ServiceTokenProvider(issuer, name, clock);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class ServletJwtConfiguration {
        @Bean
        @ConditionalOnMissingBean
        JwtDecoder jwtDecoder(JwtProperties properties) {
            return JwtSupport.servletDecoder(properties);
        }

        @Bean
        @ConditionalOnMissingBean
        JwtAuthenticationConverter jwtAuthenticationConverter() {
            return JwtSupport.authenticationConverter();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    static class ReactiveJwtConfiguration {
        @Bean
        @ConditionalOnMissingBean
        ReactiveJwtDecoder reactiveJwtDecoder(JwtProperties properties) {
            return JwtSupport.reactiveDecoder(properties);
        }
    }

    /**
     * Все Feign-клиенты платформы ходят только в {@code /internal/**}, поэтому подписываются сервисным токеном.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RequestInterceptor.class)
    static class FeignServiceTokenConfiguration {
        @Bean
        RequestInterceptor serviceTokenRequestInterceptor(ServiceTokenProvider tokens) {
            return template -> template.header(HttpHeaders.AUTHORIZATION, tokens.authorizationHeader());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(ExchangeFilterFunction.class)
    static class WebClientServiceTokenConfiguration {
        /**
         * Фильтр для WebClient: выпуск токена (HMAC, без I/O) выносится с event-loop на boundedElastic,
         * чтобы synchronized-кэш не мог заблокировать поток Netty.
         */
        @Bean
        ExchangeFilterFunction serviceTokenExchangeFilter(ServiceTokenProvider tokens) {
            return (request, next) -> Mono.fromCallable(tokens::authorizationHeader)
                    .subscribeOn(Schedulers.boundedElastic())
                    .map(header -> ClientRequest.from(request)
                            .headers(headers -> headers.set(HttpHeaders.AUTHORIZATION, header))
                            .build())
                    .flatMap(next::exchange);
        }
    }
}
