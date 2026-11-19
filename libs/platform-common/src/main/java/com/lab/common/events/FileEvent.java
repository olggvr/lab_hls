package com.lab.common.events;

import java.time.Instant;

/**
 * Файл загружен в S3 или удалён из него.
 */
public record FileEvent(
        String eventId,
        Type type,
        String fileId,
        Long ownerUserId,
        String filename,
        String contentType,
        Long size,
        Instant occurredAt) {

    public enum Type { UPLOADED, DELETED }
}
