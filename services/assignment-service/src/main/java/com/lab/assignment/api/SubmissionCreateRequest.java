package com.lab.assignment.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * studentId: ученику указывать не нужно (берётся из JWT), администратор указывает явно.
 * contentUrl — ссылка на решение, обычно ссылка file-service на файл в S3 (POST /api/files).
 */
public record SubmissionCreateRequest(
        @Positive Long studentId,
        @NotBlank @Size(max = 500)
        @Pattern(regexp = "^https?://.+", message = "должна быть ссылкой http(s)://")
        String contentUrl) {
}
