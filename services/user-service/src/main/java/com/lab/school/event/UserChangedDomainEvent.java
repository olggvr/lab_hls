package com.lab.school.event;

import com.lab.school.entity.User;

/**
 * Внутреннее (in-process) событие об изменении пользователя. Снимок данных берётся в момент
 * изменения, а в Kafka событие уходит только после коммита транзакции — см. {@link UserEventsRelay}.
 */
public record UserChangedDomainEvent(Type type, Long userId, String username, String fullName, String role) {

    public enum Type { CREATED, UPDATED, DELETED }

    public static UserChangedDomainEvent of(Type type, User user) {
        return new UserChangedDomainEvent(type, user.getId(), user.getUsername(), user.getFullName(),
                user.getRole().name());
    }
}
