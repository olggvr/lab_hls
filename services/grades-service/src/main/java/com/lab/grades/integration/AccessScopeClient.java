package com.lab.grades.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Feign-клиент user-service (Circuit Breaker + fallback). Подписывается сервисным JWT автоматически.
 */
@FeignClient(
        name = "user-service",
        contextId = "accessScopeClient",
        path = "/internal/directory",
        fallback = AccessScopeClientFallback.class)
public interface AccessScopeClient {
    @GetMapping("/access-scope/{userId}")
    AccessScopeResponse accessScope(@PathVariable("userId") Long userId);
}
