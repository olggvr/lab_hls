package com.lab.common.events;

import java.time.Instant;
import java.util.List;

/**
 * Сообщение сохранено во «входящих» получателей и должно быть мгновенно отправлено
 * подключённым клиентам (Server-Sent Events).
 */
public record NotificationEvent(
        String eventId,
        Long messageId,
        String type,
        Long senderId,
        String senderName,
        String subject,
        String body,
        List<Long> recipientIds,
        Instant createdAt) {
}
