package com.lab.assignment.service;

import com.lab.assignment.api.AssignmentCreateRequest;
import com.lab.assignment.api.AssignmentResponse;
import com.lab.assignment.api.AssignmentUpdateRequest;
import com.lab.assignment.api.CursorPage;
import com.lab.assignment.domain.AssignmentEntity;
import com.lab.assignment.event.AssignmentEventPublisher;
import com.lab.assignment.exception.BadRequestException;
import com.lab.assignment.exception.NotFoundException;
import com.lab.assignment.integration.AssignmentReferenceRequest;
import com.lab.assignment.integration.UserClient;
import com.lab.assignment.repository.AssignmentRepository;
import com.lab.assignment.security.AssignmentAccess;
import com.lab.assignment.security.Visibility;
import com.lab.assignment.validation.DomainValidator;
import com.lab.common.events.AssignmentEvent;
import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.Roles;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;

/**
 * ДЗ (Reactor + R2DBC). Каждая операция получает текущего пользователя (из JWT) и видит/меняет
 * только разрешённые ему данные:
 * SUPERVISOR — всё; TEACHER — свои ДЗ; STUDENT/PARENT — ДЗ своих классов (только чтение).
 */
@Service
@RequiredArgsConstructor
public class AssignmentService {
    private final AssignmentRepository assignmentRepository;
    private final UserClient userClient;
    private final DomainValidator domainValidator;
    private final AssignmentAccess access;
    private final AssignmentEventPublisher events;

    public Mono<CursorPage<AssignmentResponse>> scroll(Long cursor, int size, AuthenticatedUser actor) {
        int safeSize = Math.max(1, Math.min(size, 50));
        PageRequest page = PageRequest.of(0, safeSize + 1);
        return access.visibility(actor)
                .flatMapMany(visibility -> scrollSource(visibility, cursor, page))
                .collectList()
                .map(items -> {
                    boolean hasNext = items.size() > safeSize;
                    List<AssignmentResponse> pageItems = items.stream().limit(safeSize).map(this::toResponse).toList();
                    Long nextCursor = hasNext && !pageItems.isEmpty() ? pageItems.get(pageItems.size() - 1).id() : null;
                    return new CursorPage<>(pageItems, nextCursor, hasNext);
                });
    }

    public Flux<AssignmentResponse> page(int page, int size, AuthenticatedUser actor) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(1, Math.min(size, 50));
        PageRequest request = PageRequest.of(safePage, safeSize);
        return access.visibility(actor)
                .flatMapMany(visibility -> {
                    if (visibility.all()) {
                        return assignmentRepository.findAllByOrderByIdDesc(request);
                    }
                    if (visibility.teacherUserId() != null) {
                        return assignmentRepository.findByTeacherUserIdOrderByIdDesc(visibility.teacherUserId(), request);
                    }
                    return visibility.classIds().isEmpty()
                            ? Flux.<AssignmentEntity>empty()
                            : assignmentRepository.findByClassIdInOrderByIdDesc(visibility.classIds(), request);
                })
                .map(this::toResponse);
    }

    public Mono<Long> count(AuthenticatedUser actor) {
        return access.visibility(actor).flatMap(visibility -> {
            if (visibility.all()) {
                return assignmentRepository.count();
            }
            if (visibility.teacherUserId() != null) {
                return assignmentRepository.countByTeacherUserId(visibility.teacherUserId());
            }
            return visibility.classIds().isEmpty()
                    ? Mono.just(0L)
                    : assignmentRepository.countByClassIdIn(visibility.classIds());
        });
    }

    public Mono<AssignmentResponse> get(Long id, AuthenticatedUser actor) {
        return requireAssignment(id)
                .flatMap(assignment -> access.requireView(assignment, actor))
                .map(this::toResponse);
    }

    public Mono<AssignmentResponse> create(AssignmentCreateRequest request, AuthenticatedUser actor) {
        return Mono.<AssignmentReferenceRequest>defer(() -> {
                    if (actor.isSupervisor()) {
                        if (request.teacherId() == null) {
                            return Mono.error(new BadRequestException(
                                    "Администратор должен указать teacherId — от чьего имени создаётся ДЗ"));
                        }
                        return Mono.just(new AssignmentReferenceRequest(
                                request.teacherId(), null, request.classId(), request.subjectId()));
                    }
                    if (actor.hasRole(Roles.TEACHER)) {
                        return Mono.just(new AssignmentReferenceRequest(
                                request.teacherId(), actor.requireId(), request.classId(), request.subjectId()));
                    }
                    return Mono.error(new AccessDeniedException("Создавать ДЗ может только учитель или администратор"));
                })
                .flatMap(userClient::resolveAssignment)
                .flatMap(reference -> {
                    AssignmentEntity assignment = new AssignmentEntity(
                            null, reference.teacherId(), reference.teacherUserId(), reference.teacherName(),
                            reference.classId(), reference.className(), reference.subjectId(), reference.subjectName(),
                            request.title(), request.description(), request.dueDate(), LocalDateTime.now());
                    domainValidator.validate(assignment);
                    return assignmentRepository.save(assignment);
                })
                .flatMap(saved -> events.publish(AssignmentEvent.Type.CREATED, saved).thenReturn(saved))
                .map(this::toResponse);
    }

    public Mono<AssignmentResponse> update(Long id, AssignmentUpdateRequest request, AuthenticatedUser actor) {
        return requireAssignment(id)
                .flatMap(assignment -> access.requireManage(assignment, actor))
                .flatMap(assignment -> {
                    assignment.setTitle(request.title());
                    assignment.setDescription(request.description());
                    assignment.setDueDate(request.dueDate());
                    domainValidator.validate(assignment);
                    return assignmentRepository.save(assignment);
                })
                .flatMap(saved -> events.publish(AssignmentEvent.Type.UPDATED, saved).thenReturn(saved))
                .map(this::toResponse);
    }

    public Mono<Void> delete(Long id, AuthenticatedUser actor) {
        return requireAssignment(id)
                .flatMap(assignment -> access.requireManage(assignment, actor))
                .flatMap(assignment -> assignmentRepository.delete(assignment)
                        .then(events.publish(AssignmentEvent.Type.DELETED, assignment)));
    }

    public Mono<AssignmentEntity> requireAssignment(Long id) {
        return assignmentRepository.findById(id)
                .switchIfEmpty(Mono.error(new NotFoundException("Домашнее задание id=" + id + " не найдено")));
    }

    private Flux<AssignmentEntity> scrollSource(Visibility visibility, Long cursor, PageRequest page) {
        if (visibility.all()) {
            return cursor == null
                    ? assignmentRepository.findAllByOrderByIdDesc(page)
                    : assignmentRepository.findByIdLessThanOrderByIdDesc(cursor, page);
        }
        if (visibility.teacherUserId() != null) {
            return cursor == null
                    ? assignmentRepository.findByTeacherUserIdOrderByIdDesc(visibility.teacherUserId(), page)
                    : assignmentRepository.findByTeacherUserIdAndIdLessThanOrderByIdDesc(
                    visibility.teacherUserId(), cursor, page);
        }
        if (visibility.classIds().isEmpty()) {
            return Flux.empty();
        }
        return cursor == null
                ? assignmentRepository.findByClassIdInOrderByIdDesc(visibility.classIds(), page)
                : assignmentRepository.findByClassIdInAndIdLessThanOrderByIdDesc(visibility.classIds(), cursor, page);
    }

    private AssignmentResponse toResponse(AssignmentEntity entity) {
        return new AssignmentResponse(entity.getId(), entity.getTeacherId(), entity.getTeacherName(),
                entity.getClassId(), entity.getClassName(), entity.getSubjectId(), entity.getSubjectName(),
                entity.getTitle(), entity.getDescription(), entity.getDueDate(), entity.getCreatedAt());
    }
}
