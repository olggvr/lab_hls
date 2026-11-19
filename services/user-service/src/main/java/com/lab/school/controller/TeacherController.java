package com.lab.school.controller;

import com.lab.school.dto.teacher.TeacherCreateRequest;
import com.lab.school.dto.teacher.TeacherResponse;
import com.lab.school.dto.teacher.TeacherUpdateRequest;
import com.lab.school.dto.teacher.WorkloadRequest;
import com.lab.school.dto.teacher.WorkloadResponse;
import com.lab.school.service.TeacherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.lab.school.dto.common.PaginationConstants.DEFAULT_PAGE;
import static com.lab.school.dto.common.PaginationConstants.DEFAULT_PAGE_SIZE;
import static com.lab.school.dto.common.PaginationConstants.MAX_PAGE_SIZE;

@Tag(name = "Teachers", description = "Учителя и их нагрузка")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/teachers")
public class TeacherController {

    private final TeacherService teacherService;

    @Operation(summary = "Список учителей (постранично, не более 50)", description = "Доступ: любой аутентифицированный (родители получают контакты учителей)")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public ResponseEntity<List<TeacherResponse>> listTeachers(
            @RequestParam(defaultValue = DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(teacherService.listTeachers(page, size).getContent());
    }

    @Operation(summary = "Учитель по id", description = "Доступ: любой аутентифицированный (контакты учителя)")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public ResponseEntity<TeacherResponse> getTeacher(@PathVariable Long id) {
        return ResponseEntity.ok(teacherService.getTeacher(id));
    }

    @Operation(summary = "Создать профиль учителя для пользователя с ролью TEACHER", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @PostMapping
    public ResponseEntity<TeacherResponse> createTeacher(@Valid @RequestBody TeacherCreateRequest request) {
        TeacherResponse created = teacherService.createTeacher(request);
        return ResponseEntity.created(Locations.of(created.id())).body(created);
    }

    @Operation(summary = "Сменить основной предмет учителя", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @PutMapping("/{id}")
    public ResponseEntity<TeacherResponse> updateTeacher(@PathVariable Long id,
                                                         @Valid @RequestBody TeacherUpdateRequest request) {
        return ResponseEntity.ok(teacherService.updateTeacher(id, request));
    }

    @Operation(summary = "Удалить профиль учителя", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTeacher(@PathVariable Long id) {
        teacherService.deleteTeacher(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Нагрузка учителя: классы и предметы по учебным годам", description = "Доступ: любой аутентифицированный")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}/workload")
    public ResponseEntity<List<WorkloadResponse>> listWorkload(@PathVariable Long id) {
        return ResponseEntity.ok(teacherService.listWorkload(id));
    }

    @Operation(summary = "Назначить учителя на класс и предмет (M:N с доп. полем academic_year)", description = "Доступ: SUPERVISOR (назначение учителя на класс)")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @PostMapping("/{id}/workload")
    public ResponseEntity<WorkloadResponse> assignWorkload(@PathVariable Long id,
                                                           @Valid @RequestBody WorkloadRequest request) {
        WorkloadResponse created = teacherService.assignWorkload(id, request);
        return ResponseEntity.created(Locations.of(created.id())).body(created);
    }

    @Operation(summary = "Снять назначение", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @DeleteMapping("/{id}/workload/{workloadId}")
    public ResponseEntity<Void> revokeWorkload(@PathVariable Long id, @PathVariable Long workloadId) {
        teacherService.revokeWorkload(id, workloadId);
        return ResponseEntity.noContent().build();
    }
}
