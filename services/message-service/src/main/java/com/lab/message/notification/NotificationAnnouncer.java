package com.lab.message.notification;

import com.lab.message.api.MessageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.ZoneId;
import java.util.List;

/**
 * После сохранения сообщения сразу передаёт его SSE-подписчикам текущего инстанса.
 */
@Component
@RequiredArgsConstructor
public class NotificationAnnouncer {

    private final NotificationHub hub;

    public Mono<Void> announce(MessageResponse message, List<Long> recipientIds) {
        if (recipientIds.isEmpty()) {
            return Mono.empty();
        }
        NotificationEvent event = new NotificationEvent(message.id(),
                message.type().name(), message.senderId(), message.senderName(), message.subject(), message.body(),
                List.copyOf(recipientIds), message.createdAt().atZone(ZoneId.systemDefault()).toInstant());
        hub.publish(event);
        return Mono.empty();
    }
}
