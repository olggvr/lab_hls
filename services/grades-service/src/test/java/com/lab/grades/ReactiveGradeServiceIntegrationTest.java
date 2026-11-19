package com.lab.grades;

import com.lab.common.security.AuthenticatedUser;
import com.lab.grades.api.GradeRequest;
import com.lab.grades.event.GradeEventPublisher;
import com.lab.grades.integration.AccessScopeClient;
import com.lab.grades.integration.AccessScopeResponse;
import com.lab.grades.integration.AssignmentClient;
import com.lab.grades.integration.GradeAudienceClient;
import com.lab.grades.integration.GradeAudienceResponse;
import com.lab.grades.integration.GradingContextResponse;
import com.lab.grades.service.ReactiveGradeService;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
    GradeAudienceClient gradeAudienceClient;
    @MockitoBean
    AccessScopeClient accessScopeClient;
    @MockitoBean
    GradeEventPublisher events;

    @BeforeEach
    void kafkaIsMocked() {
        when(events.gradePublished(any(), any(), any())).thenReturn(Mono.empty());
    }

    private void context(long assignmentId, long studentId, long teacherId, long teacherUserId) {
        when(assignmentClient.gradingContext(assignmentId, studentId)).thenReturn(Mono.just(new GradingContextResponse(
                100L + assignmentId, assignmentId, studentId, "Student", "https://files.test/a.pdf", LocalDateTime.now(),
                teacherId, teacherUserId, "Teacher", "Homework", "Math")));
    }

    private void scope(long userId, String role, Long teacherId, List<Long> studentIds, List<Long> classIds) {
        when(accessScopeClient.accessScope(userId))
                .thenReturn(new AccessScopeResponse(userId, role, teacherId, studentIds, classIds));
    }

    @Test
    void teacherGradesOwnAssignment_eventGoesToKafka_studentSeesGrade() {
        context(1L, 10L, 20L, 2L);
        when(gradeAudienceClient.gradeAudience(10L)).thenReturn(new GradeAudienceResponse(
                10L, "Student", List.of(4L, 7L)));
        scope(4L, "STUDENT", null, List.of(10L), List.of(30L));

        StepVerifier.create(service.grade(1L, new GradeRequest(10L, 5), user(2L, "TEACHER")))
                .assertNext(response -> {
                    assertThat(response.submission().grade()).isEqualTo(5);
                    assertThat(response.notification()).isEqualTo("QUEUED");
                    assertThat(response.notifiedRecipients()).isEqualTo(2);
                })
                .verifyComplete();
        verify(events).gradePublished(any(), any(), any());

        StepVerifier.create(service.listForUser(4L, user(4L, "STUDENT")))
                .assertNext(entry -> assertThat(entry.grade()).isEqualTo(5))
                .verifyComplete();
    }

    @Test
    void anotherTeacherCannotGrade() {
        context(3L, 12L, 22L, 2L);
        when(gradeAudienceClient.gradeAudience(12L)).thenReturn(new GradeAudienceResponse(12L, "S", List.of(6L)));

        StepVerifier.create(service.grade(3L, new GradeRequest(12L, 4), user(99L, "TEACHER")))
                .expectError(AccessDeniedException.class)
                .verify();
        verify(events, never()).gradePublished(any(), any(), any());
    }

    @Test
    void gradesVisibilityDependsOnRole() {
        context(4L, 13L, 23L, 3L);
        when(gradeAudienceClient.gradeAudience(13L)).thenReturn(new GradeAudienceResponse(13L, "S", List.of(8L, 9L)));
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
                101L, 2L, 11L, "", "https://files.test/b.pdf", LocalDateTime.now(),
                21L, 3L, "Teacher", "Homework", "Math")));
        when(gradeAudienceClient.gradeAudience(11L)).thenReturn(new GradeAudienceResponse(
                11L, "Student", List.of(5L)));

        StepVerifier.create(service.grade(2L, new GradeRequest(11L, 4), user(3L, "TEACHER")))
                .expectError(ConstraintViolationException.class)
                .verify();
    }
}
