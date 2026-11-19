package com.lab.message.event;

import com.lab.common.events.AssignmentEvent;
import com.lab.common.events.EventReader;
import com.lab.common.events.FileEvent;
import com.lab.common.events.GradePublishedEvent;
import com.lab.common.events.Topics;
import com.lab.message.api.BroadcastAudience;
import com.lab.message.api.BroadcastScope;
import com.lab.message.api.GradeNotificationRequest;
import com.lab.message.domain.MessageType;
import com.lab.message.integration.BroadcastAudienceRequest;
import com.lab.message.integration.UserClient;
import com.lab.message.repository.ProcessedEventRepository;
import com.lab.message.service.ReactiveMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

/**
 * Уведомления по событиям других сервисов (асинхронно, вместо синхронного HTTP-вызова):
 * <ul>
 *     <li>{@value Topics#GRADE_EVENTS} — оценка -> ученику и родителям;</li>
 *     <li>{@value Topics#ASSIGNMENT_EVENTS} (CREATED) — новое ДЗ -> ученикам и родителям класса;</li>
 *     <li>{@value Topics#FILE_EVENTS} (UPLOADED) — файл загружен -> владельцу.</li>
 * </ul>
 * Доставка at-least-once; дубли отсекаются по eventId (таблица processed_events) в той же транзакции.
 * Поток listener-контейнера Kafka не является event-loop Netty, поэтому ожидание результата допустимо.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IncomingEventsListener {

    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final EventReader reader;
    private final ReactiveMessageService messageService;
    private final ProcessedEventRepository processedEvents;
    private final TransactionalOperator transactionalOperator;
    private final UserClient userClient;

    @KafkaListener(topics = Topics.GRADE_EVENTS, groupId = "${spring.application.name}")
    public void onGrade(String payload) {
        GradePublishedEvent event = reader.read(payload, GradePublishedEvent.class);
        GradeNotificationRequest notification = new GradeNotificationRequest(
                event.teacherUserId(), event.teacherName(),
                "Новая оценка: " + event.subjectName(),
                "Ученик " + event.studentName() + " получил оценку " + event.grade()
                        + " за задание «" + event.assignmentTitle() + "».",
                event.recipientIds());
        handleOnce(event.eventId(), Mono.just(notification), MessageType.GRADE_NOTIFICATION);
    }

    @KafkaListener(topics = Topics.ASSIGNMENT_EVENTS, groupId = "${spring.application.name}")
    public void onAssignment(String payload) {
        AssignmentEvent event = reader.read(payload, AssignmentEvent.class);
        if (event.type() != AssignmentEvent.Type.CREATED) {
            return;
        }
        Mono<GradeNotificationRequest> notification = userClient.resolveBroadcast(new BroadcastAudienceRequest(
                        event.teacherUserId(), BroadcastScope.CLASS, event.classId(), null, BroadcastAudience.ALL))
                .map(audience -> new GradeNotificationRequest(
                        event.teacherUserId(), event.teacherName(),
                        "Новое ДЗ: " + event.subjectName(),
                        "Задание «" + event.title() + "» для класса " + event.className()
                                + ", срок сдачи — " + event.dueDate() + ".",
                        audience.recipientIds()));
        handleOnce(event.eventId(), notification, MessageType.ASSIGNMENT_NOTIFICATION);
    }

    @KafkaListener(topics = Topics.FILE_EVENTS, groupId = "${spring.application.name}")
    public void onFile(String payload) {
        FileEvent event = reader.read(payload, FileEvent.class);
        if (event.type() != FileEvent.Type.UPLOADED || event.ownerUserId() == null) {
            return;
        }
        GradeNotificationRequest notification = new GradeNotificationRequest(
                event.ownerUserId(), "File Service", "Файл загружен",
                "Файл «" + event.filename() + "» (" + event.size() + " байт) сохранён в хранилище S3, id=" + event.fileId(),
                List.of(event.ownerUserId()));
        handleOnce(event.eventId(), Mono.just(notification), MessageType.FILE_NOTIFICATION);
    }

    private void handleOnce(String eventId, Mono<GradeNotificationRequest> notification, MessageType type) {
        Boolean created = processedEvents.markProcessed(eventId)
                .flatMap(first -> first
                        ? notification
                                .filter(request -> !request.recipientIds().isEmpty())
                                .flatMap(request -> messageService.notify(request, type))
                                .thenReturn(true)
                        : Mono.just(false))
                .as(transactionalOperator::transactional)
                .block(TIMEOUT);
        if (Boolean.TRUE.equals(created)) {
            log.info("Kafka event {} -> уведомление {}", eventId, type);
        } else {
            log.info("Kafka event {} уже обработан — пропуск дубля", eventId);
        }
    }
}
