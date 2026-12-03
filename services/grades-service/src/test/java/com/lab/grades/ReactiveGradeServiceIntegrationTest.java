package com.lab.grades;

import com.lab.common.security.AuthenticatedUser;
import com.lab.grades.api.GradeRequest;
import com.lab.grades.integration.AccessScopeClient;
import com.lab.grades.integration.AccessScopeResponse;
import com.lab.grades.integration.AssignmentClient;
import com.lab.grades.integration.GradingContextResponse;
import com.lab.grades.service.ReactiveGradeService;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class ReactiveGradeServiceIntegrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16.4-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static AuthenticatedUser user(long id, String role) {
        return new AuthenticatedUser(id, "user" + id, Set.of(role));
    }

    @Autowired
    ReactiveGradeService service;

    @MockitoBean
    AssignmentClient assignmentClient;
    @MockitoBean
    AccessScopeClient accessScopeClient;

    private void context(long assignmentId, long studentId, long teacherId, long teacherUserId) {
        when(assignmentClient.gradingContext(assignmentId, studentId)).thenReturn(Mono.just(new GradingContextResponse(
                100L + assignmentId, assignmentId, studentId, "Student", "Текст решения A", LocalDateTime.now(),
                teacherId, teacherUserId, "Teacher", "Homework", "Math")));
    }

    private void scope(long userId, String role, Long teacherId, List<Long> studentIds, List<Long> classIds) {
        when(accessScopeClient.accessScope(userId))
                .thenReturn(new AccessScopeResponse(userId, role, teacherId, studentIds, classIds));
    }

    @Test
    void teacherGradesOwnAssignment_studentSeesGrade() {
        context(1L, 10L, 20L, 2L);
        scope(4L, "STUDENT", null, List.of(10L), List.of(30L));

        StepVerifier.create(service.grade(1L, new GradeRequest(10L, 5), user(2L, "TEACHER")))
                .assertNext(response -> assertThat(response.submission().grade()).isEqualTo(5))
                .verifyComplete();

        StepVerifier.create(service.listForUser(4L, user(4L, "STUDENT")))
                .assertNext(entry -> assertThat(entry.grade()).isEqualTo(5))
                .verifyComplete();
    }

    @Test
    void anotherTeacherCannotGrade() {
        context(3L, 12L, 22L, 2L);

        StepVerifier.create(service.grade(3L, new GradeRequest(12L, 4), user(99L, "TEACHER")))
                .expectError(AccessDeniedException.class)
                .verify();
    }

    @Test
    void gradesVisibilityDependsOnRole() {
        context(4L, 13L, 23L, 3L);
        service.grade(4L, new GradeRequest(13L, 3), user(1L, "SUPERVISOR")).block();

        scope(8L, "STUDENT", null, List.of(13L), List.of(33L));      // ученик
        scope(9L, "PARENT", null, List.of(13L), List.of(33L));       // его родитель
        scope(50L, "PARENT", null, List.of(777L), List.of(34L));     // чужой родитель
        scope(3L, "TEACHER", 23L, List.of(), List.of(33L));          // учитель класса
        scope(60L, "TEACHER", 24L, List.of(), List.of(35L));         // учитель другого класса
        scope(61L, "STUDENT", null, List.of(14L), List.of(33L));     // одноклассник

        assertThat(service.listForUser(8L, user(9L, "PARENT")).collectList().block()).hasSize(1);
        assertThat(service.listForUser(8L, user(3L, "TEACHER")).collectList().block()).hasSize(1);
        assertThat(service.listForUser(8L, user(1L, "SUPERVISOR")).collectList().block()).hasSize(1);

        StepVerifier.create(service.listForUser(8L, user(50L, "PARENT"))).expectError(AccessDeniedException.class).verify();
        StepVerifier.create(service.listForUser(8L, user(60L, "TEACHER"))).expectError(AccessDeniedException.class).verify();
        StepVerifier.create(service.listForUser(8L, user(61L, "STUDENT"))).expectError(AccessDeniedException.class).verify();
    }

    @Test
    void rejectsInvalidDomainDataFromAssignmentService() {
        when(assignmentClient.gradingContext(2L, 11L)).thenReturn(Mono.just(new GradingContextResponse(
                101L, 2L, 11L, "", "Текст решения B", LocalDateTime.now(),
                21L, 3L, "Teacher", "Homework", "Math")));

        StepVerifier.create(service.grade(2L, new GradeRequest(11L, 4), user(3L, "TEACHER")))
                .expectError(ConstraintViolationException.class)
                .verify();
    }
}
