package com.lab.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^[\\x20-\\x7E]+$", message = "пароль должен состоять из печатных ASCII-символов")
        String password) {

    /** Пароль не попадает в логи и toString(). */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=***]";
    }
}
