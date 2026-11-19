package com.lab.assignment.event;

import com.lab.assignment.repository.AssignmentRepository;
import com.lab.assignment.repository.SubmissionRepository;
import com.lab.common.events.EventReader;
import com.lab.common.events.Topics;
import com.lab.common.events.UserChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * Сервис узнаёт об изменениях пользователей через Kafka и обновляет денормализованные ФИО
 * учителей (assignments.teacher_name) и учеников (submissions.student_name) — без синхронных вызовов.
 * <p>
 * Поток listener-контейнера Kafka — не event-loop Netty, поэтому ожидание результата R2DBC здесь допустимо;
 * ошибка приводит к повтору и затем к отправке в {@code school.user.events.DLT}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserEventsListener {

    private final EventReader reader;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;

    @KafkaListener(topics = Topics.USER_EVENTS, groupId = "${spring.application.name}")
    public void onUserChanged(String payload) {
        UserChangedEvent event = reader.read(payload, UserChangedEvent.class);
        if (event.type() != UserChangedEvent.Type.UPDATED || event.fullName() == null) {
            return;
        }
        Integer[] updated = Mono.zip(
                        assignmentRepository.renameTeacher(event.userId(), event.fullName()),
                        submissionRepository.renameStudent(event.userId(), event.fullName()))
                .map(t -> new Integer[]{t.getT1(), t.getT2()})
                .block(Duration.ofSeconds(10));
        if (updated != null && (updated[0] > 0 || updated[1] > 0)) {
            log.info("userId={} переименован: обновлено ДЗ={}, решений={}", event.userId(), updated[0], updated[1]);
        }
    }
}
