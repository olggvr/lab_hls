package com.lab.message.notification;

import com.lab.common.events.NotificationEvent;
import com.lab.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.time.Duration;

/**
 * Push-уведомления: клиент держит одно соединение и получает новые сообщения сразу, без опроса /inbox.
 * Пример: {@code curl -N -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/notifications/stream}
 */
@Tag(name = "Notifications", description = "Мгновенные уведомления (Server-Sent Events)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/notifications")
public class NotificationController {

    private static final Duration HEARTBEAT = Duration.ofSeconds(15);

    private final NotificationHub hub;

    @Operation(summary = "Поток уведомлений текущего пользователя (SSE)",
            description = "Доступ: любой аутентифицированный; приходят только сообщения, где он получатель. "
                    + "Каждые 15 с — heartbeat-комментарий, чтобы прокси не закрывали соединение.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<NotificationEvent>> stream() {
        return CurrentUser.reactive().flatMapMany(user -> {
            Flux<ServerSentEvent<NotificationEvent>> events = hub.streamFor(user.requireId())
                    .map(event -> ServerSentEvent.builder(event)
                            .id(String.valueOf(event.messageId()))
                            .event(event.type())
                            .build());
            Flux<ServerSentEvent<NotificationEvent>> heartbeat = Flux.interval(HEARTBEAT)
                    .map(tick -> ServerSentEvent.<NotificationEvent>builder().comment("heartbeat").build());
            ServerSentEvent<NotificationEvent> hello = ServerSentEvent.<NotificationEvent>builder()
                    .comment("connected as userId=" + user.id()).build();
            return Flux.concat(Flux.just(hello), Flux.merge(events, heartbeat));
        });
    }
}
