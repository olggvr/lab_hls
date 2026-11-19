package com.lab.grades.api;

/**
 * Оценка сохранена; уведомление ученику и родителям отправлено асинхронно через Kafka
 * (событие grade.published), поэтому здесь — статус постановки в очередь, а не id сообщения.
 */
public record GradeResponse(
        GradedSubmissionResponse submission,
        String notification,
        int notifiedRecipients) {
}
