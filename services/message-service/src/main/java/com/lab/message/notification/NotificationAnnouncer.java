package com.lab.message.notification;

import com.lab.common.events.DomainEventPublisher;
import com.lab.common.events.NotificationEvent;
import com.lab.common.events.Topics;
import com.lab.message.api.MessageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.ZoneId;
import java.util.List;

/**
 * Сообщение сохранено -> событие в {@value Topics#NOTIFICATION_EVENTS}. Его читают ВСЕ инстансы
 * message-service (у каждого своя consumer group), и каждый отдаёт уведомление своим SSE-подписчикам.
 * Так доставка работает при горизонтальном масштабировании.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationAnnouncer {

    private final DomainEventPublisher publisher;

    public Mono<Void> announce(MessageResponse message, List<Long> recipientIds) {
        if (recipientIds.isEmpty()) {
            return Mono.empty();
        }
        NotificationEvent event = new NotificationEvent(DomainEventPublisher.newEventId(), message.id(),
                message.type().name(), message.senderId(), message.senderName(), message.subject(), message.body(),
                List.copyOf(recipientIds), message.createdAt().atZone(ZoneId.systemDefault()).toInstant());
        return publisher.publishReactive(Topics.NOTIFICATION_EVENTS, message.id(), event)
                .onErrorResume(error -> {
                    log.warn("Онлайн-доставка сообщения id={} недоступна: {} (сообщение сохранено во входящих)",
                            message.id(), error.getMessage());
                    return Mono.empty();
                });
    }
}
