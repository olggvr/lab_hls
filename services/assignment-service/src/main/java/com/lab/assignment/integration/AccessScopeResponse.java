package com.lab.assignment.integration;

import java.util.List;

public record AccessScopeResponse(Long userId, String role, Long teacherId, List<Long> studentIds, List<Long> classIds) {
}
