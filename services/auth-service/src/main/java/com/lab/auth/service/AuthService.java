package com.lab.auth.service;

import com.lab.auth.api.LoginRequest;
import com.lab.auth.api.TokenResponse;
import com.lab.auth.integration.CredentialsVerifyRequest;
import com.lab.auth.integration.CredentialsVerifyResponse;
import com.lab.auth.integration.UserCredentialsClient;
import com.lab.common.security.TokenIssuer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserCredentialsClient credentialsClient;
    private final TokenIssuer tokenIssuer;

    public TokenResponse login(LoginRequest request) {
        CredentialsVerifyResponse verified = credentialsClient.verify(
                new CredentialsVerifyRequest(request.username(), request.password()));
        if (!verified.valid() || verified.userId() == null || verified.roles() == null || verified.roles().isEmpty()) {
            log.info("Неудачная попытка входа: username={}", request.username());
            throw new BadCredentialsException("Неверный логин или пароль");
        }
        TokenIssuer.IssuedToken token = tokenIssuer.issueUserToken(
                verified.userId(), verified.username(), verified.roles());
        log.info("Выдан токен: userId={}, roles={}", verified.userId(), verified.roles());
        return new TokenResponse(token.value(), "Bearer", token.expiresIn(), token.expiresAt(),
                verified.userId(), verified.username(), verified.roles());
    }
}
