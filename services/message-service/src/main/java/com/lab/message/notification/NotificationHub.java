package com.lab.message.notification;

import com.lab.common.events.NotificationEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.time.Duration;

/**
 * Горячий поток уведомлений этого инстанса. Каждый SSE-клиент подписывается с фильтром по своему userId.
 * directBestEffort: медленный клиент не тормозит остальных (ему уведомление пропускается,
 * но оно в любом случае остаётся во «Входящих»).
 */
@Component
public class NotificationHub {

    private final Sinks.Many<NotificationEvent> sink = Sinks.many().multicast().directBestEffort();

    public void publish(NotificationEvent event) {
        sink.emitNext(event, Sinks.EmitFailureHandler.busyLooping(Duration.ofMillis(100)));
    }

    public Flux<NotificationEvent> streamFor(Long userId) {
        return sink.asFlux().filter(event -> event.recipientIds().contains(userId));
    }

    public int subscribers() {
        return sink.currentSubscriberCount();
    }
}
