package com.lab.common.security;

import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import reactor.core.publisher.Mono;

/**
 * Доступ к текущему пользователю для servlet- и reactive-сервисов.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** Servlet-стек (Spring MVC): контекст хранится в ThreadLocal. */
    public static AuthenticatedUser get() {
        return AuthenticatedUser.from(SecurityContextHolder.getContext().getAuthentication());
    }

    /** Reactive-стек (WebFlux): контекст хранится в Reactor Context. */
    public static Mono<AuthenticatedUser> reactive() {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .map(AuthenticatedUser::from)
                .switchIfEmpty(Mono.error(new AuthenticationCredentialsNotFoundException("Требуется аутентификация")));
    }
}
