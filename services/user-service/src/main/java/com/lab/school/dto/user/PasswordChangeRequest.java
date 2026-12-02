package com.lab.school.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordChangeRequest(
        @NotBlank
        @Size(max = 72, message = "пароль не может быть длиннее 72 символов")
        @Pattern(regexp = "^[\\x20-\\x7E]+$", message = "пароль должен состоять из печатных ASCII-символов")
        String currentPassword,
        @NotBlank
        @Size(min = 8, max = 72, message = "длина пароля — от 8 до 72 символов")
        @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
        String newPassword) {

    @Override
    public String toString() {
        return "PasswordChangeRequest[***]";
    }
}
