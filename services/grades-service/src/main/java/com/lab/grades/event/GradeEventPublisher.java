package com.lab.grades.event;

import com.lab.common.events.DomainEventPublisher;
import com.lab.common.events.GradePublishedEvent;
import com.lab.common.events.Topics;
import com.lab.grades.config.NotificationProperties;
import com.lab.grades.domain.GradeEntity;
import com.lab.grades.integration.GradeAudienceResponse;
import com.lab.grades.integration.GradingContextResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Оценка сохранена -> событие в {@value Topics#GRADE_EVENTS} (ключ — submissionId).
 * message-service создаёт уведомление и сразу доставляет его ученику и родителям.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GradeEventPublisher {

    private final DomainEventPublisher publisher;
    private final NotificationProperties notifications;

    public Mono<Void> gradePublished(GradeEntity grade, GradingContextResponse context, GradeAudienceResponse audience) {
        if (!notifications.enabled()) {
            log.info("Уведомления об оценках отключены (app.notifications.enabled=false)");
            return Mono.empty();
        }
        GradePublishedEvent event = new GradePublishedEvent(DomainEventPublisher.newEventId(),
                grade.getSubmissionId(), grade.getAssignmentId(), grade.getAssignmentTitle(), grade.getSubjectName(),
                grade.getStudentId(), grade.getStudentName(), grade.getGrade(),
                context.teacherUserId(), context.teacherName(), audience.recipientIds(), Instant.now());
        return publisher.publishReactive(Topics.GRADE_EVENTS, grade.getSubmissionId(), event)
                .doOnSuccess(ignored -> log.info("grade.published submissionId={} -> {} получателей",
                        grade.getSubmissionId(), audience.recipientIds().size()))
                .onErrorResume(error -> {
                    log.warn("Событие об оценке submissionId={} не опубликовано: {}",
                            grade.getSubmissionId(), error.getMessage());
                    return Mono.empty();
                });
    }
}
