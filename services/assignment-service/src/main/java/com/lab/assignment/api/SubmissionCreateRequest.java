package com.lab.assignment.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * studentId: ученику указывать не нужно (берётся из JWT), администратор указывает явно.
 * content — текст решения; файлы в ЛР3 не используются.
 */
public record SubmissionCreateRequest(
        @Positive Long studentId,
        @NotBlank @Size(max = 5000)
        String content) {
}
