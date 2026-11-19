package com.lab.school.integration;

import java.util.List;

public record CredentialsVerifyResponse(boolean valid, Long userId, String username, List<String> roles) {

    public static CredentialsVerifyResponse invalid() {
        return new CredentialsVerifyResponse(false, null, null, List.of());
    }
}
