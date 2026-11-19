package com.lab.common.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenIssuerTest {

    static final String SECRET = "unit-test-secret-unit-test-secret-0123456789";

    static TokenIssuer issuer(String secret, String iss, Clock clock) {
        JwtProperties properties = new JwtProperties(secret, iss, Duration.ofMinutes(30), Duration.ofMinutes(5));
        return new TokenIssuer(new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(JwtSupport.secretKey(properties))),
                properties, clock);
    }

    static JwtDecoder decoder() {
        return JwtSupport.servletDecoder(new JwtProperties(SECRET, "school-auth", null, null));
    }

    @Test
    void userTokenContainsIdentityAndRoles_andMapsToRoleAuthorities() {
        String token = issuer(SECRET, "school-auth", Clock.systemUTC())
                .issueUserToken(42L, "ivanova", List.of("TEACHER")).value();

        Jwt jwt = decoder().decode(token);
        assertThat(jwt.getSubject()).isEqualTo("ivanova");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("TEACHER");

        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.hasRole(Roles.TEACHER)).isTrue();
        assertThat(user.isSupervisor()).isFalse();

        JwtAuthenticationToken authentication =
                (JwtAuthenticationToken) JwtSupport.authenticationConverter().convert(jwt);
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_TEACHER");
    }

    @Test
    void serviceTokenHasOnlyServiceRole_andNoUserId() {
        Jwt jwt = decoder().decode(issuer(SECRET, "school-auth", Clock.systemUTC())
                .issueServiceToken("grades-service").value());
        assertThat(jwt.getSubject()).isEqualTo("service:grades-service");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("SERVICE");
        assertThat(AuthenticatedUser.from(jwt).id()).isNull();
    }

    @Test
    void userCannotReceiveServiceRole() {
        TokenIssuer issuer = issuer(SECRET, "school-auth", Clock.systemUTC());
        assertThatThrownBy(() -> issuer.issueUserToken(1L, "x", List.of("SERVICE")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> issuer.issueUserToken(1L, "x", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        String token = issuer(SECRET, "school-auth", past).issueUserToken(1L, "x", List.of("STUDENT")).value();
        assertThatThrownBy(() -> decoder().decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tokenFromAnotherIssuerOrKeyIsRejected() {
        String foreignIssuer = issuer(SECRET, "evil", Clock.systemUTC()).issueUserToken(1L, "x", List.of("STUDENT")).value();
        assertThatThrownBy(() -> decoder().decode(foreignIssuer)).isInstanceOf(JwtValidationException.class);

        String foreignKey = issuer("another-secret-another-secret-0123456789", "school-auth", Clock.systemUTC())
                .issueUserToken(1L, "x", List.of("SUPERVISOR")).value();
        assertThatThrownBy(() -> decoder().decode(foreignKey))
                .isInstanceOf(org.springframework.security.oauth2.jwt.BadJwtException.class);
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        assertThatThrownBy(() -> new JwtProperties("short", null, null, null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void serviceTokenIsCachedUntilCloseToExpiry() {
        ServiceTokenProvider provider = new ServiceTokenProvider(
                issuer(SECRET, "school-auth", Clock.systemUTC()), "assignment-service", Clock.systemUTC());
        assertThat(provider.token()).isEqualTo(provider.token());
        assertThat(provider.authorizationHeader()).startsWith("Bearer ");
    }
}
