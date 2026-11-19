package com.lab.grades.api;

import com.lab.common.security.CurrentUser;
import com.lab.grades.service.ReactiveGradeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Tag(name = "Grades", description = "Оценки (Reactor + Spring Data JPA)")
@RestController
@Validated
@RequiredArgsConstructor
public class GradeController {
    private final ReactiveGradeService gradeService;

    @Operation(summary = "Выставить оценку за решение",
            description = "Доступ: TEACHER — автор ДЗ, или SUPERVISOR. Уведомление ученику и родителям уходит через Kafka.")
    @PreAuthorize("hasAnyRole('TEACHER','SUPERVISOR')")
    @PostMapping("/api/assignments/{assignmentId}/grade")
    public Mono<GradeResponse> grade(
            @PathVariable @Positive Long assignmentId, @Valid @RequestBody GradeRequest request) {
        return CurrentUser.reactive().flatMap(user -> gradeService.grade(assignmentId, request, user));
    }

    @Operation(summary = "Оценки пользователя (логика зависит от роли)",
            description = "Доступ: STUDENT — только свои; PARENT — свои дети; TEACHER — свои ученики и только по своим ДЗ; "
                    + "SUPERVISOR — любые. Для учителя/родителя с собственным id — оценки по своим ДЗ / своих детей.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/api/users/{userId}/grades")
    public Flux<GradeEntryResponse> grades(@PathVariable @Positive Long userId) {
        return CurrentUser.reactive().flatMapMany(user -> gradeService.listForUser(userId, user));
    }
}
