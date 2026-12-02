package com.lab.school.integration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CredentialsVerifyRequest(@NotBlank @Size(max = 50) String username,
                                       @NotBlank @Size(max = 72)
                                       @Pattern(regexp = "^[\\x20-\\x7E]+$") String password) {
    @Override
    public String toString() {
        return "CredentialsVerifyRequest[username=" + username + ", password=***]";
    }
}
