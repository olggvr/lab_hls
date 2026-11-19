package com.lab.school.integration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * teacherId — явно (если ДЗ создаёт администратор), teacherUserId — из JWT учителя.
 * Если указаны оба, они обязаны совпадать: учитель не может создать ДЗ от имени коллеги.
 */
public record AssignmentReferenceRequest(
        @Positive Long teacherId,
        @Positive Long teacherUserId,
        @NotNull @Positive Long classId,
        @NotNull @Positive Long subjectId) {

    @AssertTrue(message = "нужен teacherId или teacherUserId")
    public boolean isTeacherSpecified() {
        return teacherId != null || teacherUserId != null;
    }
}
