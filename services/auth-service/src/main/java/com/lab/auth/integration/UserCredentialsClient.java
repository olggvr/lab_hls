package com.lab.auth.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Проверка пароля выполняется в user-service: хеш BCrypt никогда не покидает сервис-владелец.
 * Вызов подписывается сервисным токеном (роль SERVICE) — см. PlatformSecurityAutoConfiguration.
 */
@FeignClient(
        name = "user-service",
        contextId = "userCredentialsClient",
        path = "/internal/auth",
        fallback = UserCredentialsClientFallback.class)
public interface UserCredentialsClient {
    @PostMapping("/verify")
    CredentialsVerifyResponse verify(@RequestBody CredentialsVerifyRequest request);
}
