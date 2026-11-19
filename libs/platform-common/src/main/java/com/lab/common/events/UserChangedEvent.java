package com.lab.common.events;

import java.time.Instant;

/**
 * Пользователь создан, изменён или удалён. Содержит идентификаторы профилей,
 * чтобы потребители могли обновить свои денормализованные копии без обратного вызова.
 */
public record UserChangedEvent(
        String eventId,
        Type type,
        Long userId,
        String username,
        String fullName,
        String role,
        Long teacherId,
        Long studentId,
        Long parentId,
        Instant occurredAt) {

    public enum Type { CREATED, UPDATED, DELETED }
}
