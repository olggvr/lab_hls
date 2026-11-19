package com.lab.common.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Objects;

/**
 * Фабрики декодеров и конвертеров JWT. Все сервисы проверяют токен одинаково:
 * подпись HS256, срок действия, издатель, наличие ролей и тип токена.
 */
public final class JwtSupport {

    private JwtSupport() {
    }

    public static SecretKey secretKey(JwtProperties properties) {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public static NimbusJwtDecoder servletDecoder(JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey(properties))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(validator(properties));
        return decoder;
    }

    public static NimbusReactiveJwtDecoder reactiveDecoder(JwtProperties properties) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withSecretKey(secretKey(properties))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(validator(properties));
        return decoder;
    }

    /**
     * Claim {@code roles} -> authorities {@code ROLE_*}, principal = {@code sub}.
     */
    public static JwtAuthenticationConverter authenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(SecurityClaims.ROLES);
        authorities.setAuthorityPrefix(SecurityClaims.AUTHORITY_PREFIX);
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        converter.setPrincipalClaimName(JwtClaimNames.SUB);
        return converter;
    }

    public static Converter<Jwt, Mono<AbstractAuthenticationToken>> reactiveAuthenticationConverter() {
        return new ReactiveJwtAuthenticationConverterAdapter(authenticationConverter());
    }

    static OAuth2TokenValidator<Jwt> validator(JwtProperties properties) {
        OAuth2TokenValidator<Jwt> roles = new JwtClaimValidator<Collection<?>>(SecurityClaims.ROLES,
                value -> value != null && !value.isEmpty());
        OAuth2TokenValidator<Jwt> type = new JwtClaimValidator<String>(SecurityClaims.TOKEN_TYPE,
                value -> SecurityClaims.TYPE_USER.equals(value) || SecurityClaims.TYPE_SERVICE.equals(value));
        OAuth2TokenValidator<Jwt> userHasId = jwt -> {
            boolean userToken = SecurityClaims.TYPE_USER.equals(jwt.getClaimAsString(SecurityClaims.TOKEN_TYPE));
            return !userToken || Objects.nonNull(jwt.getClaims().get(SecurityClaims.USER_ID))
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "В пользовательском токене нет claim uid", null));
        };
        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), roles, type, userHasId);
    }
}
