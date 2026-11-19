package com.lab.common.security;

/**
 * Роли ролевой модели (RBAC). Строковые константы — чтобы использовать их в
 * {@code @PreAuthorize} и в коде одинаково.
 */
public final class Roles {

    public static final String SUPERVISOR = "SUPERVISOR";
    public static final String TEACHER = "TEACHER";
    public static final String STUDENT = "STUDENT";
    public static final String PARENT = "PARENT";

    private Roles() {
    }
}
