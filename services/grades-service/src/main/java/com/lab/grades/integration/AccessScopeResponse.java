package com.lab.grades.integration;

import java.util.List;

/**
 * Зона видимости пользователя из user-service: роль, профиль учителя, дети/свой профиль ученика, классы.
 */
public record AccessScopeResponse(Long userId, String role, Long teacherId, List<Long> studentIds, List<Long> classIds) {

    public GradeScopeResponse toGradeScope() {
        return new GradeScopeResponse(role, studentIds, teacherId);
    }
}
