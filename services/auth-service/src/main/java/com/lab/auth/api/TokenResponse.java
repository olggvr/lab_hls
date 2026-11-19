package com.lab.auth.api;

import java.time.Instant;
import java.util.List;

public record TokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant expiresAt,
        Long userId,
        String username,
        List<String> roles) {
}
