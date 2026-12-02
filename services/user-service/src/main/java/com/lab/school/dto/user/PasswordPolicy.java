package com.lab.school.dto.user;

/**
 * Минимальные требования к паролю: латинская буква, цифра и только печатные ASCII-символы.
 * ASCII гарантирует, что ограничение DTO в 72 символа одновременно соблюдает
 * ограничение BCrypt в 72 байта и не допускает обрезания пароля.
 */
public final class PasswordPolicy {
    public static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d)[\\x20-\\x7E]+$";
    public static final String MESSAGE = "пароль должен содержать латинскую букву, цифру и только печатные ASCII-символы";

    private PasswordPolicy() {
    }
}
