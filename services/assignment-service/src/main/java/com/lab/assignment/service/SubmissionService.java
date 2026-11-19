package com.lab.assignment.service;

import com.lab.assignment.api.GradingContextResponse;
import com.lab.assignment.api.SubmissionCreateRequest;
import com.lab.assignment.api.SubmissionResponse;
import com.lab.assignment.domain.AssignmentEntity;
import com.lab.assignment.domain.SubmissionEntity;
import com.lab.assignment.exception.BadRequestException;
import com.lab.assignment.exception.ConflictException;
import com.lab.assignment.exception.NotFoundException;
import com.lab.assignment.integration.StudentReferenceRequest;
import com.lab.assignment.integration.UserClient;
import com.lab.assignment.repository.SubmissionRepository;
import com.lab.assignment.security.AssignmentAccess;
import com.lab.assignment.validation.DomainValidator;
import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.Roles;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class SubmissionService {
    private final SubmissionRepository submissionRepository;
    private final AssignmentService assignmentService;
    private final UserClient userClient;
    private final TransactionalOperator transactionalOperator;
    private final DomainValidator domainValidator;
    private final AssignmentAccess access;

    /**
     * Отправка решения. STUDENT — только от своего имени (studentId из JWT), SUPERVISOR — за указанного ученика.
     */
    public Mono<SubmissionResponse> submit(Long assignmentId, SubmissionCreateRequest request, AuthenticatedUser actor) {
        return assignmentService.requireAssignment(assignmentId)
                .flatMap(assignment -> resolveSubmittingStudent(request, actor)
                        .flatMap(studentId -> userClient.resolveStudent(
                                new StudentReferenceRequest(studentId, assignment.getClassId()))))
                .flatMap(student -> submissionRepository.existsByAssignmentIdAndStudentId(
                                        assignmentId, student.studentId())
                                .flatMap(exists -> exists
                                        ? Mono.error(new ConflictException("Ученик уже отправил решение этого задания"))
                                        : save(new SubmissionEntity(
                                                null, assignmentId, student.studentId(), student.studentUserId(),
                                                student.studentName(), request.contentUrl(), LocalDateTime.now(),
                                                "SUBMITTED"))))
                .map(this::toResponse)
                .as(transactionalOperator::transactional);
    }

    /**
     * Решения по ДЗ: автор ДЗ и администратор видят все; ученик — только своё; родитель — своих детей.
     */
    public Flux<SubmissionResponse> list(Long assignmentId, AuthenticatedUser actor) {
        return assignmentService.requireAssignment(assignmentId)
                .flatMap(assignment -> access.requireView(assignment, actor))
                .flatMapMany(assignment -> {
                    boolean manager = actor.isSupervisor()
                            || (actor.hasRole(Roles.TEACHER) && actor.requireId().equals(assignment.getTeacherUserId()));
                    if (manager) {
                        return submissionRepository.findByAssignmentIdOrderByIdAsc(assignmentId);
                    }
                    return access.scope(actor).flatMapMany(scope -> scope.studentIds().isEmpty()
                            ? Flux.<SubmissionEntity>empty()
                            : submissionRepository.findByAssignmentIdAndStudentIdInOrderByIdAsc(
                            assignmentId, scope.studentIds()));
                })
                .map(this::toResponse);
    }

    private Mono<Long> resolveSubmittingStudent(SubmissionCreateRequest request, AuthenticatedUser actor) {
        if (actor.isSupervisor()) {
            return request.studentId() != null ? Mono.just(request.studentId())
                    : Mono.error(new BadRequestException("Администратор должен указать studentId"));
        }
        if (!actor.hasRole(Roles.STUDENT)) {
            return Mono.error(new AccessDeniedException("Отправлять решения может только ученик"));
        }
        return access.scope(actor).flatMap(scope -> {
            if (scope.studentIds().isEmpty()) {
                return Mono.<Long>error(new AccessDeniedException("У пользователя нет профиля ученика"));
            }
            Long own = scope.studentIds().get(0);
            if (request.studentId() != null && !request.studentId().equals(own)) {
                return Mono.<Long>error(new AccessDeniedException("Нельзя отправить решение от имени другого ученика"));
            }
            return Mono.just(own);
        });
    }

    public Mono<GradingContextResponse> gradingContext(Long assignmentId, Long studentId) {
        return Mono.zip(assignmentService.requireAssignment(assignmentId),
                        submissionRepository.findByAssignmentIdAndStudentId(assignmentId, studentId)
                                .switchIfEmpty(Mono.error(new NotFoundException(
                                        "Решение ученика id=" + studentId + " по заданию id=" + assignmentId
                                                + " не найдено"))))
                .map(tuple -> toGradingContext(tuple.getT1(), tuple.getT2()));
    }

    private GradingContextResponse toGradingContext(AssignmentEntity assignment, SubmissionEntity submission) {
        return new GradingContextResponse(
                submission.getId(), assignment.getId(), submission.getStudentId(),
                submission.getStudentName(), submission.getContentUrl(), submission.getSubmittedAt(),
                assignment.getTeacherId(), assignment.getTeacherUserId(), assignment.getTeacherName(),
                assignment.getTitle(), assignment.getSubjectName());
    }

    private SubmissionResponse toResponse(SubmissionEntity entity) {
        return new SubmissionResponse(entity.getId(), entity.getAssignmentId(), entity.getStudentId(),
                entity.getStudentName(), entity.getContentUrl(), entity.getSubmittedAt(), null,
                entity.getStatus(), null);
    }

    private Mono<SubmissionEntity> save(SubmissionEntity submission) {
        domainValidator.validate(submission);
        return submissionRepository.save(submission);
    }
}
