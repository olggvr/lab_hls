package com.lab.file.api;

import java.time.Instant;

public record FileResponse(String id, String filename, String contentType, long size, Long ownerUserId,
                           Instant uploadedAt, String downloadUrl) {
}
