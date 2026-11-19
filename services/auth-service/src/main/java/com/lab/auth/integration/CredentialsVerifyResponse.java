package com.lab.auth.integration;

import java.util.List;

/**
 * Ответ user-service: valid=false при неверном логине или пароле (без уточнения причины).
 */
public record CredentialsVerifyResponse(boolean valid, Long userId, String username, List<String> roles) {
}
