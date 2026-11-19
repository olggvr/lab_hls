package com.lab.school.dto.user;

import com.lab.school.entity.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank @Size(min = 3, max = 50)
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "может содержать только латиницу, цифры и . _ -")
        String username,

        @NotBlank @Size(max = 150)
        String fullName,

        @NotBlank @Email @Size(max = 150)
        String email,

        @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "некорректный номер телефона")
        String phone,

        @NotNull
        UserRole role,

        @NotBlank
        @Size(min = 8, max = 72, message = "длина пароля — от 8 до 72 символов")
        @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
        String password
) {
    /** Пароль не попадает в логи. */
    @Override
    public String toString() {
        return "UserCreateRequest[username=" + username + ", fullName=" + fullName + ", email=" + email
                + ", phone=" + phone + ", role=" + role + ", password=***]";
    }
}
