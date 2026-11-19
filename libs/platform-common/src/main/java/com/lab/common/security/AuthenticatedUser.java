package com.lab.common.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Текущий пользователь, восстановленный из проверенного JWT. Источник истины для
 * «чьи данные можно показывать» — идентификаторы из тела запроса не используются.
 *
 * @param id       users.id (null для сервисного токена)
 * @param username логин
 * @param roles    роли без префикса ROLE_
 */
public record AuthenticatedUser(Long id, String username, Set<String> roles) {

    public static AuthenticatedUser from(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken token) {
            return from(token.getToken());
        }
        throw new AuthenticationCredentialsNotFoundException("Требуется JWT-аутентификация");
    }

    public static AuthenticatedUser from(Jwt jwt) {
        Object rawId = jwt.getClaims().get(SecurityClaims.USER_ID);
        Long id = rawId instanceof Number number ? number.longValue() : null;
        Collection<String> roles = jwt.getClaimAsStringList(SecurityClaims.ROLES);
        return new AuthenticatedUser(id, jwt.getSubject(), roles == null ? Set.of() : Set.copyOf(roles));
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasAnyRole(String... candidates) {
        for (String candidate : candidates) {
            if (roles.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    public boolean isSupervisor() {
        return hasRole(Roles.SUPERVISOR);
    }

    /**
     * Основная роль для выбора бизнес-логики: SUPERVISOR > TEACHER > PARENT > STUDENT.
     */
    public String primaryRole() {
        return List.of(Roles.SUPERVISOR, Roles.TEACHER, Roles.PARENT, Roles.STUDENT).stream()
                .filter(roles::contains)
                .findFirst()
                .orElse(roles.stream().sorted().collect(Collectors.joining(",")));
    }

    public Long requireId() {
        if (id == null) {
            throw new AuthenticationCredentialsNotFoundException("В токене нет идентификатора пользователя");
        }
        return id;
    }
}
