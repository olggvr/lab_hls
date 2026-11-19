package com.lab.school.controller;

import com.lab.common.security.CurrentUser;
import com.lab.school.dto.user.PasswordChangeRequest;
import com.lab.school.dto.user.PasswordResetRequest;
import com.lab.school.dto.user.RoleRequest;
import com.lab.school.dto.user.UserCreateRequest;
import com.lab.school.dto.user.UserResponse;
import com.lab.school.dto.user.UserUpdateRequest;
import com.lab.school.entity.enums.UserRole;
import com.lab.school.service.UserService;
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

@Tag(name = "Users", description = "Пользователи и их роли")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    @Operation(summary = "Список пользователей (постранично, не более 50)", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @GetMapping
    public ResponseEntity<List<UserResponse>> listUsers(
            @RequestParam(defaultValue = DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok(userService.listUsers(page, size).getContent());
    }

    @Operation(summary = "Текущий пользователь", description = "Доступ: любой аутентифицированный")
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me() {
        return ResponseEntity.ok(userService.getUser(CurrentUser.get().requireId()));
    }

    @Operation(summary = "Сменить свой пароль", description = "Доступ: любой аутентифицированный; нужен текущий пароль")
    @PutMapping("/me/password")
    public ResponseEntity<Void> changeOwnPassword(@Valid @RequestBody PasswordChangeRequest request) {
        userService.changePassword(CurrentUser.get().requireId(), request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Пользователь по id", description = "Доступ: SUPERVISOR или сам пользователь")
    @PreAuthorize("@access.canViewUser(#id)")
    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(userService.getUser(id));
    }

    @Operation(summary = "Создать пользователя (с паролем)", description = "Доступ: только SUPERVISOR. "
            + "Пароль хешируется BCrypt и никогда не возвращается в ответах.")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @PostMapping
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserCreateRequest request) {
        UserResponse created = userService.createUser(request);
        return ResponseEntity.created(Locations.of(created.id())).body(created);
    }

    @Operation(summary = "Обновить ФИО, email и телефон", description = "Доступ: SUPERVISOR или сам пользователь")
    @PreAuthorize("hasRole('SUPERVISOR') or @access.isSelf(#id)")
    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateUser(@PathVariable Long id,
                                                   @Valid @RequestBody UserUpdateRequest request) {
        return ResponseEntity.ok(userService.updateUser(id, request));
    }

    @Operation(summary = "Сбросить пароль пользователя", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @PutMapping("/{id}/password")
    public ResponseEntity<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody PasswordResetRequest request) {
        userService.resetPassword(id, request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Удалить пользователя", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Добавить пользователю роль (M:N users <-> roles)", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @PostMapping("/{id}/roles")
    public ResponseEntity<UserResponse> addRole(@PathVariable Long id, @Valid @RequestBody RoleRequest request) {
        return ResponseEntity.ok(userService.addRole(id, request.role()));
    }

    @Operation(summary = "Снять с пользователя дополнительную роль", description = "Доступ: SUPERVISOR")
    @PreAuthorize("hasRole('SUPERVISOR')")
    @DeleteMapping("/{id}/roles/{role}")
    public ResponseEntity<UserResponse> removeRole(@PathVariable Long id, @PathVariable UserRole role) {
        return ResponseEntity.ok(userService.removeRole(id, role));
    }

}
