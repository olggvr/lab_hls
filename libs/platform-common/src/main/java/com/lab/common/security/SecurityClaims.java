package com.lab.common.security;

/**
 * Имена claim'ов и ролей, которые понимают все сервисы.
 */
public final class SecurityClaims {

    /** Идентификатор пользователя (users.id). */
    public static final String USER_ID = "uid";
    /** Список ролей без префикса: ["TEACHER"]. */
    public static final String ROLES = "roles";
    /** Тип токена: {@link #TYPE_USER} или {@link #TYPE_SERVICE}. */
    public static final String TOKEN_TYPE = "typ";

    public static final String TYPE_USER = "user";
    public static final String TYPE_SERVICE = "service";

    /** Роль, которую получает только сервисный токен. Нужна для доступа к /internal/**. */
    public static final String ROLE_SERVICE = "SERVICE";
    public static final String AUTHORITY_PREFIX = "ROLE_";

    private SecurityClaims() {
    }
}
