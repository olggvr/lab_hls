package com.lab.assignment.security;

import java.util.List;

/**
 * Какие ДЗ видит пользователь:
 * SUPERVISOR — все; TEACHER — свои (teacherUserId); STUDENT/PARENT — ДЗ своих классов (classIds).
 */
public record Visibility(boolean all, Long teacherUserId, List<Long> classIds) {

    public static Visibility everything() {
        return new Visibility(true, null, List.of());
    }

    public static Visibility ownedBy(Long teacherUserId) {
        return new Visibility(false, teacherUserId, List.of());
    }

    public static Visibility classes(List<Long> classIds) {
        return new Visibility(false, null, classIds == null ? List.of() : List.copyOf(classIds));
    }

    public boolean allows(Long assignmentTeacherUserId, Long assignmentClassId) {
        return all
                || (teacherUserId != null && teacherUserId.equals(assignmentTeacherUserId))
                || classIds.contains(assignmentClassId);
    }
}
