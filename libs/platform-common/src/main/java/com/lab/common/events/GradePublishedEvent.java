package com.lab.common.events;

import java.time.Instant;
import java.util.List;

/**
 * Учитель выставил оценку. recipientIds — users.id ученика и его родителей.
 */
public record GradePublishedEvent(
        String eventId,
        Long submissionId,
        Long assignmentId,
        String assignmentTitle,
        String subjectName,
        Long studentId,
        String studentName,
        Integer grade,
        Long teacherUserId,
        String teacherName,
        List<Long> recipientIds,
        Instant occurredAt) {
}
