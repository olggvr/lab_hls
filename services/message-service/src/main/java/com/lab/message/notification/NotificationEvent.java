package com.lab.message.notification;

import java.time.Instant;
import java.util.List;

public record NotificationEvent(
        Long messageId,
        String type,
        Long senderId,
        String senderName,
        String subject,
        String body,
        List<Long> recipientIds,
        Instant occurredAt) {
}
