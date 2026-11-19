package com.lab.school.event;

import com.lab.common.events.DomainEventPublisher;
import com.lab.common.events.Topics;
import com.lab.common.events.UserChangedEvent;
import com.lab.school.entity.Parent;
import com.lab.school.entity.Student;
import com.lab.school.entity.Teacher;
import com.lab.school.service.ParentService;
import com.lab.school.service.StudentService;
import com.lab.school.service.TeacherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

/**
 * Передаёт изменения пользователей в Kafka (топик {@value Topics#USER_EVENTS}) после коммита:
 * если транзакция откатилась, событие не уйдёт и потребители не увидят несуществующих данных.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserEventsRelay {

    private final DomainEventPublisher publisher;
    private final TeacherService teacherService;
    private final StudentService studentService;
    private final ParentService parentService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserChanged(UserChangedDomainEvent event) {
        boolean deleted = event.type() == UserChangedDomainEvent.Type.DELETED;
        Long teacherId = deleted ? null : teacherService.findTeacherByUserId(event.userId()).map(Teacher::getId).orElse(null);
        Long studentId = deleted ? null : studentService.findStudentByUserId(event.userId()).map(Student::getId).orElse(null);
        Long parentId = deleted ? null : parentService.findParentByUserId(event.userId()).map(Parent::getId).orElse(null);
        UserChangedEvent message = new UserChangedEvent(
                DomainEventPublisher.newEventId(),
                UserChangedEvent.Type.valueOf(event.type().name()),
                event.userId(), event.username(), event.fullName(), event.role(),
                teacherId, studentId, parentId, Instant.now());
        publisher.publish(Topics.USER_EVENTS, event.userId(), message);
        log.info("user event {} userId={} -> {}", event.type(), event.userId(), Topics.USER_EVENTS);
    }
}
