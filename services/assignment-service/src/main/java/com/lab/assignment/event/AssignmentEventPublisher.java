package com.lab.assignment.event;

import com.lab.assignment.domain.AssignmentEntity;
import com.lab.common.events.AssignmentEvent;
import com.lab.common.events.DomainEventPublisher;
import com.lab.common.events.Topics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Публикует изменения ДЗ в {@value Topics#ASSIGNMENT_EVENTS}. Ошибка Kafka не отменяет сохранённое ДЗ:
 * уведомление — побочный эффект, он логируется (улучшение — transactional outbox).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssignmentEventPublisher {

    private final DomainEventPublisher publisher;

    public Mono<Void> publish(AssignmentEvent.Type type, AssignmentEntity assignment) {
        AssignmentEvent event = new AssignmentEvent(DomainEventPublisher.newEventId(), type, assignment.getId(),
                assignment.getTeacherUserId(), assignment.getTeacherName(), assignment.getClassId(),
                assignment.getClassName(), assignment.getSubjectName(), assignment.getTitle(),
                assignment.getDueDate(), Instant.now());
        return publisher.publishReactive(Topics.ASSIGNMENT_EVENTS, assignment.getId(), event)
                .doOnSuccess(ignored -> log.info("assignment event {} id={}", type, assignment.getId()))
                .onErrorResume(error -> {
                    log.warn("Событие {} по ДЗ id={} не опубликовано: {}", type, assignment.getId(), error.getMessage());
                    return Mono.empty();
                });
    }
}
