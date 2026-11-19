package com.lab.common.events;

/**
 * Топики Kafka платформы. Ключ сообщения — идентификатор агрегата, чтобы события
 * одного объекта попадали в одну партицию и обрабатывались по порядку.
 */
public final class Topics {

    /** user-service -> assignment/grades: изменения пользователей (синхронизация денормализованных ФИО). */
    public static final String USER_EVENTS = "school.user.events";
    /** assignment-service -> message-service: новое ДЗ -> уведомление ученикам и родителям. */
    public static final String ASSIGNMENT_EVENTS = "school.assignment.events";
    /** grades-service -> message-service: выставлена оценка -> уведомление ученику и родителям. */
    public static final String GRADE_EVENTS = "school.grade.events";
    /** file-service -> message-service: файл загружен/удалён в S3. */
    public static final String FILE_EVENTS = "school.file.events";
    /** message-service -> все инстансы message-service: доставка уведомлений онлайн-клиентам (SSE). */
    public static final String NOTIFICATION_EVENTS = "school.notification.events";

    private Topics() {
    }
}
