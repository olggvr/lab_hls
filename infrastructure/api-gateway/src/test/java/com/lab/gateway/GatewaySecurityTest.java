package com.lab.gateway;

import com.lab.common.security.TokenIssuer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

/**
 * JWT-фильтр Gateway: без токена — 401, /internal/** закрыт даже с токеном, вход и Swagger открыты.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.enabled=false",
        "spring.cloud.bus.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "app.kafka.topics.create=false",
        "app.security.jwt.secret=test-secret-test-secret-test-secret-0123456789"
})
@AutoConfigureWebTestClient
class GatewaySecurityTest {

    @Autowired
    WebTestClient client;

    @Autowired
    TokenIssuer tokenIssuer;

    @Test
    void apiWithoutToken_returns401() {
        client.get().uri("/api/users").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    }

    @Test
    void apiWithForgedToken_returns401() {
        client.get().uri("/api/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.invalid")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void internalEndpointsAreClosedEvenWithValidToken() {
        String token = tokenIssuer.issueUserToken(1L, "admin", List.of("SUPERVISOR")).value();
        client.post().uri("/internal/auth/verify")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden();
        client.get().uri("/user-service/internal/directory/access-scope/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void rolesClaimIsMappedToSpringRoleAuthority() {
        String token = tokenIssuer.issueUserToken(1L, "admin", List.of("SUPERVISOR")).value();
        client.get().uri("/actuator")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void loginIsPublic() {
        // маршрута в тесте нет (нет Config Server), но фильтр безопасности запрос пропустил: не 401/403
        client.post().uri("/api/auth/login").exchange()
                .expectStatus().value(status -> org.assertj.core.api.Assertions.assertThat(status).isNotIn(401, 403));
    }
}
