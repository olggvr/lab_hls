package com.lab.school.controller;

import com.lab.school.integration.CredentialsVerifyRequest;
import com.lab.school.integration.CredentialsVerifyResponse;
import com.lab.school.service.CredentialsService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Внутренний API для auth-service. Доступен только с сервисным токеном (ROLE_SERVICE),
 * а API Gateway не пропускает /internal/** снаружи.
 */
@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/auth")
public class InternalAuthController {

    private final CredentialsService credentialsService;

    @PostMapping("/verify")
    public CredentialsVerifyResponse verify(@Valid @RequestBody CredentialsVerifyRequest request) {
        return credentialsService.verify(request);
    }
}
