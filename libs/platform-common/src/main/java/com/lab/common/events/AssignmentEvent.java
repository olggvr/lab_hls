package com.lab.common.events;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Домашнее задание создано, изменено или удалено.
 */
public record AssignmentEvent(
        String eventId,
        Type type,
        Long assignmentId,
        Long teacherUserId,
        String teacherName,
        Long classId,
        String className,
        String subjectName,
        String title,
        LocalDate dueDate,
        Instant occurredAt) {

    public enum Type { CREATED, UPDATED, DELETED }
}
