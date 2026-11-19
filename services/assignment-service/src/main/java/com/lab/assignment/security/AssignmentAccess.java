package com.lab.assignment.security;

import com.lab.assignment.domain.AssignmentEntity;
import com.lab.assignment.integration.AccessScopeResponse;
import com.lab.assignment.integration.UserClient;
import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.Roles;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Правила доступа к ДЗ и решениям в зависимости от текущего пользователя.
 */
@Component
@RequiredArgsConstructor
public class AssignmentAccess {

    private final UserClient userClient;

    public Mono<Visibility> visibility(AuthenticatedUser actor) {
        if (actor.isSupervisor()) {
            return Mono.just(Visibility.everything());
        }
        if (actor.hasRole(Roles.TEACHER)) {
            return Mono.just(Visibility.ownedBy(actor.requireId()));
        }
        if (actor.hasAnyRole(Roles.STUDENT, Roles.PARENT)) {
            return scope(actor).map(scope -> Visibility.classes(scope.classIds()));
        }
        return Mono.error(new AccessDeniedException("Нет доступа к домашним заданиям"));
    }

    public Mono<AccessScopeResponse> scope(AuthenticatedUser actor) {
        return userClient.accessScope(actor.requireId());
    }

    /** Изменять и удалять ДЗ, смотреть все решения: администратор или учитель-автор. */
    public Mono<AssignmentEntity> requireManage(AssignmentEntity assignment, AuthenticatedUser actor) {
        boolean allowed = actor.isSupervisor()
                || (actor.hasRole(Roles.TEACHER) && actor.requireId().equals(assignment.getTeacherUserId()));
        return allowed ? Mono.just(assignment)
                : Mono.error(new AccessDeniedException("Управлять ДЗ может только его автор или администратор"));
    }

    public Mono<AssignmentEntity> requireView(AssignmentEntity assignment, AuthenticatedUser actor) {
        return visibility(actor).flatMap(visibility -> visibility.allows(assignment.getTeacherUserId(), assignment.getClassId())
                ? Mono.just(assignment)
                : Mono.<AssignmentEntity>error(new AccessDeniedException("ДЗ id=" + assignment.getId() + " недоступно")));
    }
}
