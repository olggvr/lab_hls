package com.lab.school.integration;

import java.util.List;

/**
 * «Зона видимости» пользователя для других сервисов:
 * STUDENT — свой studentId и класс; PARENT — дети и их классы; TEACHER — teacherId и классы нагрузки.
 */
public record AccessScopeResponse(Long userId, String role, Long teacherId, List<Long> studentIds, List<Long> classIds) {
}
