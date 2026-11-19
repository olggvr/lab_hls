package com.lab.assignment.integration;

/**
 * teacherId — указан администратором явно; teacherUserId — users.id учителя из JWT.
 */
public record AssignmentReferenceRequest(Long teacherId, Long teacherUserId, Long classId, Long subjectId) {
}
