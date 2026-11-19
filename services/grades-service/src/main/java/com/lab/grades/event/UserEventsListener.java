package com.lab.grades.event;

import com.lab.common.events.EventReader;
import com.lab.common.events.Topics;
import com.lab.common.events.UserChangedEvent;
import com.lab.grades.service.GradePersistenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Изменение ФИО ученика в user-service -> обновление денормализованного grades.student_name.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserEventsListener {

    private final EventReader reader;
    private final GradePersistenceService persistenceService;

    @KafkaListener(topics = Topics.USER_EVENTS, groupId = "${spring.application.name}")
    public void onUserChanged(String payload) {
        UserChangedEvent event = reader.read(payload, UserChangedEvent.class);
        if (event.type() == UserChangedEvent.Type.UPDATED && event.studentId() != null && event.fullName() != null) {
            int updated = persistenceService.renameStudent(event.studentId(), event.fullName());
            if (updated > 0) {
                log.info("studentId={} переименован в оценках: {} строк", event.studentId(), updated);
            }
        }
    }
}
