package com.lab.assignment.api;

import com.lab.assignment.service.AssignmentService;
import com.lab.assignment.service.SubmissionService;
import com.lab.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Tag(name = "Assignments", description = "Домашние задания и решения (Reactor + R2DBC)")
@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/assignments")
public class AssignmentController {
    private final AssignmentService assignmentService;
    private final SubmissionService submissionService;

    @Operation(summary = "Infinite scroll по ДЗ (без total)",
            description = "Доступ: SUPERVISOR — все; TEACHER — свои; STUDENT/PARENT — ДЗ своих классов")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public Mono<CursorPage<AssignmentResponse>> scroll(
            @RequestParam(required = false) @Positive Long cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return CurrentUser.reactive().flatMap(user -> assignmentService.scroll(cursor, size, user));
    }

    @Operation(summary = "Страница ДЗ + X-Total-Count",
            description = "Доступ: SUPERVISOR — все; TEACHER — свои; STUDENT/PARENT — ДЗ своих классов")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/page")
    public Flux<AssignmentResponse> page(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            ServerHttpResponse response) {
        return CurrentUser.reactive().flatMapMany(user -> assignmentService.count(user)
                .doOnNext(total -> response.getHeaders().set("X-Total-Count", String.valueOf(total)))
                .thenMany(assignmentService.page(page, size, user)));
    }

    @Operation(summary = "ДЗ по id", description = "Доступ: тот, кому ДЗ видно (см. список)")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public Mono<AssignmentResponse> get(@PathVariable @Positive Long id) {
        return CurrentUser.reactive().flatMap(user -> assignmentService.get(id, user));
    }

    @Operation(summary = "Создать ДЗ",
            description = "Доступ: TEACHER (по своим классам/предметам, teacherId из JWT) или SUPERVISOR (teacherId обязателен). "
                    + "Событие assignment.CREATED уходит в Kafka -> уведомления ученикам и родителям класса.")
    @PreAuthorize("hasAnyRole('TEACHER','SUPERVISOR')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<AssignmentResponse> create(@Valid @RequestBody AssignmentCreateRequest request) {
        return CurrentUser.reactive().flatMap(user -> assignmentService.create(request, user));
    }

    @Operation(summary = "Изменить ДЗ", description = "Доступ: учитель-автор или SUPERVISOR")
    @PreAuthorize("hasAnyRole('TEACHER','SUPERVISOR')")
    @PutMapping("/{id}")
    public Mono<AssignmentResponse> update(
            @PathVariable @Positive Long id, @Valid @RequestBody AssignmentUpdateRequest request) {
        return CurrentUser.reactive().flatMap(user -> assignmentService.update(id, request, user));
    }

    @Operation(summary = "Удалить ДЗ", description = "Доступ: учитель-автор или SUPERVISOR")
    @PreAuthorize("hasAnyRole('TEACHER','SUPERVISOR')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@PathVariable @Positive Long id) {
        return CurrentUser.reactive().flatMap(user -> assignmentService.delete(id, user));
    }

    @Operation(summary = "Отправить решение",
            description = "Доступ: STUDENT (от своего имени, studentId из JWT) или SUPERVISOR (studentId обязателен)")
    @PreAuthorize("hasAnyRole('STUDENT','SUPERVISOR')")
    @PostMapping("/{id}/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<SubmissionResponse> submit(
            @PathVariable @Positive Long id, @Valid @RequestBody SubmissionCreateRequest request) {
        return CurrentUser.reactive().flatMap(user -> submissionService.submit(id, request, user));
    }

    @Operation(summary = "Решения по ДЗ",
            description = "Доступ: автор ДЗ и SUPERVISOR — все решения; STUDENT — своё; PARENT — своих детей")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}/submissions")
    public Flux<SubmissionResponse> submissions(@PathVariable @Positive Long id) {
        return CurrentUser.reactive().flatMapMany(user -> submissionService.list(id, user));
    }
}
