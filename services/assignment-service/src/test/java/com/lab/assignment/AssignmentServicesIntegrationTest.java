package com.lab.assignment;

import com.lab.assignment.api.AssignmentCreateRequest;
import com.lab.assignment.api.AssignmentUpdateRequest;
import com.lab.assignment.api.SubmissionCreateRequest;
import com.lab.assignment.event.AssignmentEventPublisher;
import com.lab.assignment.integration.AccessScopeResponse;
import com.lab.assignment.integration.AssignmentReferenceRequest;
import com.lab.assignment.integration.AssignmentReferenceResponse;
import com.lab.assignment.integration.StudentReferenceResponse;
import com.lab.assignment.integration.UserClient;
import com.lab.assignment.service.AssignmentService;
import com.lab.assignment.service.SubmissionService;
import com.lab.common.events.AssignmentEvent;
import com.lab.common.security.AuthenticatedUser;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class AssignmentServicesIntegrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16.4-alpine");

    static final AuthenticatedUser SUPERVISOR = new AuthenticatedUser(1L, "admin", Set.of("SUPERVISOR"));

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url", () -> "r2dbc:postgresql://" + POSTGRES.getHost() + ":"
                + POSTGRES.getMappedPort(5432) + "/" + POSTGRES.getDatabaseName());
        registry.add("spring.r2dbc.username", POSTGRES::getUsername);
        registry.add("spring.r2dbc.password", POSTGRES::getPassword);
    }

    @Autowired
    AssignmentService assignmentService;

    @Autowired
    SubmissionService submissionService;

    @MockitoBean
    UserClient userClient;

    @MockitoBean
    AssignmentEventPublisher events;

    @BeforeEach
    void kafkaIsMocked() {
        when(events.publish(any(), any())).thenReturn(Mono.empty());
    }

    private static AuthenticatedUser teacher(long userId) {
        return new AuthenticatedUser(userId, "teacher" + userId, Set.of("TEACHER"));
    }

    private static AuthenticatedUser student(long userId) {
        return new AuthenticatedUser(userId, "student" + userId, Set.of("STUDENT"));
    }

    private void scope(long userId, String role, List<Long> studentIds, List<Long> classIds) {
        when(userClient.accessScope(userId)).thenReturn(Mono.just(
                new AccessScopeResponse(userId, role, null, studentIds, classIds)));
    }

    @Test
    void assignmentAndSubmissionAreStoredReactively() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                11L, 21L, "Teacher", 31L, "7A", 41L, "Math")));
        when(userClient.resolveStudent(any())).thenReturn(Mono.just(new StudentReferenceResponse(
                51L, 61L, "Student", 31L)));
        scope(61L, "STUDENT", List.of(51L), List.of(31L));

        StepVerifier.create(assignmentService.create(new AssignmentCreateRequest(
                        null, 31L, 41L, "Homework", "Description", LocalDate.now().plusDays(1)), teacher(21L))
                .flatMap(assignment -> submissionService.submit(assignment.id(),
                                new SubmissionCreateRequest(null, "https://files.test/solution.pdf"), student(61L))
                        .flatMap(submission -> submissionService.gradingContext(assignment.id(), 51L))))
                .assertNext(context -> {
                    assertThat(context.teacherUserId()).isEqualTo(21L);
                    assertThat(context.studentId()).isEqualTo(51L);
                    assertThat(context.assignmentTitle()).isEqualTo("Homework");
                })
                .verifyComplete();
    }

    @Test
    void teacherCreatesAssignmentOnlyAsHimself_andEventIsPublished() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                16L, 26L, "Teacher", 36L, "6A", 46L, "History")));

        assignmentService.create(new AssignmentCreateRequest(
                null, 36L, 46L, "Dates", null, LocalDate.now().plusDays(1)), teacher(26L)).block();

        ArgumentCaptor<AssignmentReferenceRequest> reference = ArgumentCaptor.forClass(AssignmentReferenceRequest.class);
        verify(userClient).resolveAssignment(reference.capture());
        assertThat(reference.getValue().teacherUserId()).isEqualTo(26L);
        verify(events).publish(eq(AssignmentEvent.Type.CREATED), any());
    }

    @Test
    void studentCannotCreateAssignment_supervisorMustNameTeacher() {
        StepVerifier.create(assignmentService.create(new AssignmentCreateRequest(
                        null, 1L, 1L, "X", null, LocalDate.now().plusDays(1)), student(70L)))
                .expectError(AccessDeniedException.class)
                .verify();
        StepVerifier.create(assignmentService.create(new AssignmentCreateRequest(
                        null, 1L, 1L, "X", null, LocalDate.now().plusDays(1)), SUPERVISOR))
                .expectErrorMessage("Администратор должен указать teacherId — от чьего имени создаётся ДЗ")
                .verify();
    }

    @Test
    void visibilityDependsOnCurrentUser() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                17L, 27L, "Owner", 37L, "5A", 47L, "Art")));
        var own = assignmentService.create(new AssignmentCreateRequest(
                null, 37L, 47L, "Draw", null, LocalDate.now().plusDays(2)), teacher(27L)).block();
        assertThat(own).isNotNull();

        // автор видит и может менять; другой учитель — нет
        assertThat(assignmentService.get(own.id(), teacher(27L)).block()).isNotNull();
        StepVerifier.create(assignmentService.get(own.id(), teacher(28L)))
                .expectError(AccessDeniedException.class).verify();
        StepVerifier.create(assignmentService.update(own.id(), new AssignmentUpdateRequest(
                        "Hack", null, LocalDate.now().plusDays(3)), teacher(28L)))
                .expectError(AccessDeniedException.class).verify();

        // ученик класса 5A видит, ученик другого класса — нет
        scope(80L, "STUDENT", List.of(800L), List.of(37L));
        scope(81L, "STUDENT", List.of(801L), List.of(999L));
        assertThat(assignmentService.get(own.id(), student(80L)).block()).isNotNull();
        StepVerifier.create(assignmentService.get(own.id(), student(81L)))
                .expectError(AccessDeniedException.class).verify();
        assertThat(assignmentService.page(0, 50, student(81L)).collectList().block())
                .extracting("id").doesNotContain(own.id());
        assertThat(assignmentService.count(student(80L)).block()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void studentCannotSubmitForAnotherStudent() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                18L, 28L, "Teacher", 38L, "4A", 48L, "Music")));
        var assignment = assignmentService.create(new AssignmentCreateRequest(
                null, 38L, 48L, "Song", null, LocalDate.now().plusDays(2)), teacher(28L)).block();
        scope(90L, "STUDENT", List.of(900L), List.of(38L));

        StepVerifier.create(submissionService.submit(assignment.id(),
                        new SubmissionCreateRequest(901L, "https://files.test/x.pdf"), student(90L)))
                .expectError(AccessDeniedException.class)
                .verify();
    }

    @Test
    void supportsPagingUpdatingListingAndDeletingAssignments() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                12L, 22L, "Second Teacher", 32L, "8B", 42L, "Physics")));
        when(userClient.resolveStudent(any())).thenReturn(Mono.just(new StudentReferenceResponse(
                52L, 62L, "Second Student", 32L)));

        var first = assignmentService.create(new AssignmentCreateRequest(
                12L, 32L, 42L, "First", "Description", LocalDate.now().plusDays(2)), SUPERVISOR).block();
        var second = assignmentService.create(new AssignmentCreateRequest(
                12L, 32L, 42L, "Second", "Description", LocalDate.now().plusDays(3)), SUPERVISOR).block();

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(assignmentService.get(first.id(), SUPERVISOR).block().title()).isEqualTo("First");
        assertThat(assignmentService.scroll(null, 1, SUPERVISOR).block().hasNext()).isTrue();
        assertThat(assignmentService.scroll(second.id(), 50, SUPERVISOR).block().items()).isNotEmpty();
        assertThat(assignmentService.scroll(null, 50, teacher(22L)).block().items()).isNotEmpty();
        assertThat(assignmentService.count(SUPERVISOR).block()).isGreaterThanOrEqualTo(2);
        assertThat(assignmentService.page(-1, 100, SUPERVISOR).collectList().block()).hasSizeGreaterThanOrEqualTo(2);

        var updated = assignmentService.update(first.id(), new AssignmentUpdateRequest(
                "Updated", "New description", LocalDate.now().plusDays(4)), teacher(22L)).block();
        assertThat(updated.title()).isEqualTo("Updated");

        var submission = submissionService.submit(first.id(),
                new SubmissionCreateRequest(52L, "https://files.test/second.pdf"), SUPERVISOR).block();
        assertThat(submissionService.list(first.id(), teacher(22L)).collectList().block())
                .extracting("id").contains(submission.id());

        assignmentService.delete(first.id(), teacher(22L)).block();
        StepVerifier.create(assignmentService.get(first.id(), SUPERVISOR))
                .expectErrorMessage("Домашнее задание id=" + first.id() + " не найдено")
                .verify();
    }

    @Test
    void rejectsDuplicateSubmissionWithoutBreakingReactiveTransaction() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                13L, 23L, "Teacher", 33L, "9A", 43L, "Chemistry")));
        when(userClient.resolveStudent(any())).thenReturn(Mono.just(new StudentReferenceResponse(
                53L, 63L, "Student", 33L)));

        var assignment = assignmentService.create(new AssignmentCreateRequest(
                13L, 33L, 43L, "Lab", "Description", LocalDate.now().plusDays(5)), SUPERVISOR).block();
        var request = new SubmissionCreateRequest(53L, "https://files.test/duplicate.pdf");
        assertThat(assignment).isNotNull();
        submissionService.submit(assignment.id(), request, SUPERVISOR).block();

        StepVerifier.create(submissionService.submit(assignment.id(), request, SUPERVISOR))
                .expectErrorMessage("Ученик уже отправил решение этого задания")
                .verify();
        assertThat(submissionService.list(assignment.id(), SUPERVISOR).collectList().block()).hasSize(1);
    }

    @Test
    void reportsMissingAssignmentAndMissingStudentSubmission() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                14L, 24L, "Teacher", 34L, "10A", 44L, "Biology")));
        var assignment = assignmentService.create(new AssignmentCreateRequest(
                14L, 34L, 44L, "Essay", null, LocalDate.now().plusDays(6)), SUPERVISOR).block();
        assertThat(assignment).isNotNull();

        StepVerifier.create(submissionService.submit(Long.MAX_VALUE,
                        new SubmissionCreateRequest(54L, "https://files.test/missing.pdf"), SUPERVISOR))
                .expectErrorMessage("Домашнее задание id=" + Long.MAX_VALUE + " не найдено")
                .verify();
        StepVerifier.create(submissionService.gradingContext(assignment.id(), 999L))
                .expectErrorMessage("Решение ученика id=999 по заданию id=" + assignment.id() + " не найдено")
                .verify();
    }

    @Test
    void rejectsInvalidDomainDataReturnedByDownstreamService() {
        when(userClient.resolveAssignment(any())).thenReturn(Mono.just(new AssignmentReferenceResponse(
                15L, 25L, "", 35L, "11A", 45L, "Geography")));

        StepVerifier.create(assignmentService.create(new AssignmentCreateRequest(
                        15L, 35L, 45L, "Map", null, LocalDate.now().plusDays(7)), SUPERVISOR))
                .expectError(ConstraintViolationException.class)
                .verify();
    }
}
