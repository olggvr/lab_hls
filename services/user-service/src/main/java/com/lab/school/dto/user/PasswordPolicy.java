package com.lab.school.dto.user;

/**
 * Минимальные требования к паролю: латинская буква и цифра. Длина 8..72 —
 * верхняя граница из-за ограничения BCrypt (учитываются только первые 72 байта).
 */
public final class PasswordPolicy {
    public static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d).+$";
    public static final String MESSAGE = "пароль должен содержать хотя бы одну латинскую букву и одну цифру";

    private PasswordPolicy() {
    }
}
