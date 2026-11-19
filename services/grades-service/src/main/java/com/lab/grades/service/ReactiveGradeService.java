package com.lab.grades.service;

import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.Roles;
import com.lab.grades.api.GradeEntryResponse;
import com.lab.grades.api.GradeRequest;
import com.lab.grades.api.GradeResponse;
import com.lab.grades.api.GradedSubmissionResponse;
import com.lab.grades.domain.GradeEntity;
import com.lab.grades.event.GradeEventPublisher;
import com.lab.grades.integration.AccessScopeClient;
import com.lab.grades.integration.AccessScopeResponse;
import com.lab.grades.integration.AssignmentClient;
import com.lab.grades.integration.GradeAudienceClient;
import com.lab.grades.integration.GradeAudienceResponse;
import com.lab.grades.integration.GradingContextResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

/**
 * Оценки (Reactor + Spring Data JPA): блокирующий JPA вынесен на boundedElastic.
 * <ul>
 *     <li>выставить оценку — учитель-автор ДЗ или SUPERVISOR;</li>
 *     <li>оценки пользователя — сам пользователь, SUPERVISOR, родитель ученика,
 *     учитель класса ученика (только по своим ДЗ).</li>
 * </ul>
 * Уведомление о новой оценке уходит в Kafka, message-service доставляет его получателям сразу (SSE).
 */
@Service
@RequiredArgsConstructor
public class ReactiveGradeService {
    private final AssignmentClient assignmentClient;
    private final GradeAudienceClient gradeAudienceClient;
    private final AccessScopeClient accessScopeClient;
    private final GradePersistenceService persistenceService;
    private final GradeEventPublisher events;

    public Mono<GradeResponse> grade(Long assignmentId, GradeRequest request, AuthenticatedUser actor) {
        return assignmentClient.gradingContext(assignmentId, request.studentId())
                .flatMap(context -> requireAuthor(context, actor))
                .zipWith(blocking(() -> gradeAudienceClient.gradeAudience(request.studentId())), GradeContext::new)
                .flatMap(context -> blocking(() -> persistenceService.save(context.assignment(), request.grade()))
                        .map(saved -> new PersistedGrade(context, saved)))
                .flatMap(result -> events.gradePublished(result.grade(), result.context().assignment(),
                                result.context().audience())
                        .thenReturn(toResponse(result.grade(), result.context().audience())));
    }

    public Flux<GradeEntryResponse> listForUser(Long userId, AuthenticatedUser actor) {
        return blocking(() -> accessScopeClient.accessScope(userId))
                .flatMapMany(target -> resolveGrades(target, actor))
                .map(this::toEntry);
    }

    private Flux<GradeEntity> resolveGrades(AccessScopeResponse target, AuthenticatedUser actor) {
        if (actor.isSupervisor() || target.userId().equals(actor.id())) {
            return blockingMany(() -> persistenceService.findForScope(target.toGradeScope()));
        }
        boolean targetIsStudent = Roles.STUDENT.equals(target.role());
        if (targetIsStudent && actor.hasRole(Roles.PARENT)) {
            return blocking(() -> accessScopeClient.accessScope(actor.requireId()))
                    .flatMapMany(own -> own.studentIds().containsAll(target.studentIds()) && !target.studentIds().isEmpty()
                            ? blockingMany(() -> persistenceService.findForScope(target.toGradeScope()))
                            : Flux.<GradeEntity>error(new AccessDeniedException("Родитель видит оценки только своих детей")));
        }
        if (targetIsStudent && actor.hasRole(Roles.TEACHER)) {
            return blocking(() -> accessScopeClient.accessScope(actor.requireId()))
                    .flatMapMany(own -> intersects(own.classIds(), target.classIds())
                            ? blockingMany(() -> persistenceService.findForStudentsOfTeacher(target.studentIds(), own.teacherId()))
                            : Flux.<GradeEntity>error(new AccessDeniedException("Учитель видит оценки только своих учеников")));
        }
        return Flux.error(new AccessDeniedException("Нет доступа к оценкам пользователя id=" + target.userId()));
    }

    private Mono<GradingContextResponse> requireAuthor(GradingContextResponse context, AuthenticatedUser actor) {
        boolean allowed = actor.isSupervisor()
                || (actor.hasRole(Roles.TEACHER) && actor.requireId().equals(context.teacherUserId()));
        return allowed ? Mono.just(context)
                : Mono.error(new AccessDeniedException("Оценку ставит только учитель — автор задания"));
    }

    private static boolean intersects(List<Long> left, List<Long> right) {
        return left.stream().anyMatch(right::contains);
    }

    private static <T> Mono<T> blocking(java.util.concurrent.Callable<T> call) {
        return Mono.fromCallable(call).subscribeOn(Schedulers.boundedElastic());
    }

    private static <T> Flux<T> blockingMany(java.util.concurrent.Callable<List<T>> call) {
        return blocking(call).flatMapMany(Flux::fromIterable);
    }

    private GradeResponse toResponse(GradeEntity grade, GradeAudienceResponse audience) {
        GradedSubmissionResponse submission = new GradedSubmissionResponse(
                grade.getSubmissionId(), grade.getAssignmentId(), grade.getStudentId(), grade.getStudentName(),
                grade.getContentUrl(), grade.getSubmittedAt(), grade.getGrade(), "GRADED", grade.getGradedAt());
        return new GradeResponse(submission, "QUEUED", audience.recipientIds().size());
    }

    private GradeEntryResponse toEntry(GradeEntity grade) {
        return new GradeEntryResponse(grade.getSubmissionId(), grade.getAssignmentId(), grade.getAssignmentTitle(),
                grade.getSubjectName(), grade.getStudentId(), grade.getStudentName(), grade.getGrade(),
                grade.getGradedAt());
    }

    private record GradeContext(GradingContextResponse assignment, GradeAudienceResponse audience) {
    }

    private record PersistedGrade(GradeContext context, GradeEntity grade) {
    }
}
