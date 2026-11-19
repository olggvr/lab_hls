package com.lab.message.api;

import com.lab.common.security.CurrentUser;
import com.lab.message.service.ReactiveMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Tag(name = "Messages", description = "Сообщения и рассылки (Reactor + R2DBC)")
@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/messages")
public class MessageController {
    private final ReactiveMessageService messageService;

    @Operation(summary = "Личное сообщение", description = "Доступ: любой аутентифицированный; отправитель — текущий пользователь")
    @PreAuthorize("isAuthenticated()")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<MessageResponse> sendDirect(@Valid @RequestBody DirectMessageRequest request) {
        return CurrentUser.reactive().flatMap(user -> messageService.sendDirect(request, user));
    }

    @Operation(summary = "Массовая рассылка по классу / параллели / школе",
            description = "Доступ: TEACHER или SUPERVISOR. Получатели сразу получают уведомление (SSE).")
    @PreAuthorize("hasAnyRole('TEACHER','SUPERVISOR')")
    @PostMapping("/broadcast")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<MessageResponse> broadcast(@Valid @RequestBody BroadcastRequest request) {
        return CurrentUser.reactive().flatMap(user -> messageService.broadcast(request, user));
    }

    @Operation(summary = "Сообщение по id", description = "Доступ: отправитель, получатель или SUPERVISOR")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public Mono<MessageResponse> getMessage(@PathVariable @Positive Long id) {
        return CurrentUser.reactive().flatMap(user -> messageService.getMessage(id, user));
    }

    @Operation(summary = "Мои входящие", description = "Доступ: любой аутентифицированный; только свои сообщения")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/inbox")
    public Flux<InboxItemResponse> listInbox(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return CurrentUser.reactive().flatMapMany(user -> messageService.listInbox(user.requireId(), page, size));
    }

    @Operation(summary = "Отметить сообщение прочитанным", description = "Доступ: получатель (только в своих входящих)")
    @PreAuthorize("isAuthenticated()")
    @PatchMapping("/{id}/read")
    public Mono<InboxItemResponse> markRead(@PathVariable @Positive Long id) {
        return CurrentUser.reactive().flatMap(user -> messageService.markRead(id, user.requireId()));
    }

    @Operation(summary = "Удалить сообщение", description = "Доступ: отправитель или SUPERVISOR")
    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteMessage(@PathVariable @Positive Long id) {
        return CurrentUser.reactive().flatMap(user -> messageService.deleteMessage(id, user));
    }
}
