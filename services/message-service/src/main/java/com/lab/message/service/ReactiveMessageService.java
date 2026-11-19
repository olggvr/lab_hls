package com.lab.message.service;

import com.lab.message.api.BroadcastRequest;
import com.lab.message.api.DirectMessageRequest;
import com.lab.message.api.GradeNotificationRequest;
import com.lab.message.api.InboxItemResponse;
import com.lab.message.api.MessageResponse;
import com.lab.message.api.NotificationResponse;
import com.lab.message.domain.MessageEntity;
import com.lab.message.domain.MessageType;
import com.lab.message.domain.RecipientEntity;
import com.lab.message.exception.NotFoundException;
import com.lab.message.integration.UserClient;
import com.lab.message.integration.AudienceResponse;
import com.lab.message.integration.BroadcastAudienceRequest;
import com.lab.message.integration.DirectAudienceRequest;
import com.lab.message.repository.MessageRepository;
import com.lab.message.repository.RecipientRepository;
import com.lab.message.validation.DomainValidator;
import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.Roles;
import com.lab.message.notification.NotificationAnnouncer;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReactiveMessageService {
    private final MessageRepository messageRepository;
    private final RecipientRepository recipientRepository;
    private final UserClient userClient;
    private final TransactionalOperator transactionalOperator;
    private final DomainValidator domainValidator;
    private final NotificationAnnouncer notifications;

    /** Личное сообщение. Отправитель — всегда текущий пользователь из JWT. */
    public Mono<MessageResponse> sendDirect(DirectMessageRequest request, AuthenticatedUser actor) {
        return userClient.resolveDirect(new DirectAudienceRequest(actor.requireId(), request.recipientIds()))
                .flatMap(audience -> saveMessage(audience, request.subject(), request.body(), MessageType.DIRECT));
    }

    /** Массовая рассылка по классу/параллели/школе: TEACHER или SUPERVISOR (проверяется и в user-service). */
    public Mono<MessageResponse> broadcast(BroadcastRequest request, AuthenticatedUser actor) {
        if (!actor.hasAnyRole(Roles.TEACHER, Roles.SUPERVISOR)) {
            return Mono.error(new AccessDeniedException("Массовую рассылку может делать только учитель или администратор"));
        }
        BroadcastAudienceRequest audienceRequest = new BroadcastAudienceRequest(
                actor.requireId(), request.scope(), request.classId(), request.year(), request.audience());
        return userClient.resolveBroadcast(audienceRequest)
                .flatMap(audience -> saveMessage(audience, request.subject(), request.body(), MessageType.BROADCAST));
    }

    public Mono<NotificationResponse> notifyGrade(GradeNotificationRequest request) {
        return notify(request, MessageType.GRADE_NOTIFICATION);
    }

    /** Системное уведомление (из события Kafka) — без проверки прав: отправитель уже проверен сервисом-источником. */
    public Mono<NotificationResponse> notify(GradeNotificationRequest request, MessageType type) {
        AudienceResponse audience = new AudienceResponse(
                request.senderId(), request.senderName(), request.recipientIds());
        return saveMessage(audience, request.subject(), request.body(), type)
                .map(message -> new NotificationResponse(message.id(), message.recipientsCount(), true));
    }

    /** Сообщение видят отправитель, получатели и SUPERVISOR. */
    public Mono<MessageResponse> getMessage(Long id, AuthenticatedUser actor) {
        return requireMessage(id)
                .flatMap(message -> requireParticipant(message, actor))
                .flatMap(message -> recipientRepository.findByMessageId(id).count()
                        .map(count -> toResponse(message, count.intValue())));
    }

    public Flux<InboxItemResponse> listInbox(Long userId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(1, Math.min(size, 50));
        return recipientRepository.findByUserIdOrderByIdDesc(userId)
                .skip((long) safePage * safeSize)
                .take(safeSize)
                .concatMap(recipient -> requireMessage(recipient.messageId())
                        .map(message -> toInbox(message, recipient)));
    }

    @Transactional
    public Mono<InboxItemResponse> markRead(Long messageId, Long userId) {
        return recipientRepository.findByMessageIdAndUserId(messageId, userId)
                .switchIfEmpty(Mono.error(new NotFoundException("Сообщение не найдено во входящих пользователя")))
                .map(RecipientEntity::markRead)
                .doOnNext(domainValidator::validate)
                .flatMap(recipientRepository::save)
                .flatMap(recipient -> requireMessage(messageId).map(message -> toInbox(message, recipient)));
    }

    /** Удалить сообщение целиком: отправитель или SUPERVISOR. */
    @Transactional
    public Mono<Void> deleteMessage(Long id, AuthenticatedUser actor) {
        return requireMessage(id)
                .flatMap(message -> actor.isSupervisor() || message.senderId().equals(actor.id())
                        ? Mono.just(message)
                        : Mono.<MessageEntity>error(new AccessDeniedException("Удалить сообщение может только отправитель")))
                .flatMap(message -> recipientRepository.deleteByMessageId(id)
                        .then(messageRepository.delete(message)));
    }

    protected Mono<MessageResponse> saveMessage(
            AudienceResponse audience, String subject, String body, MessageType type) {
        MessageEntity message = new MessageEntity(
                audience.senderId(), audience.senderName(), subject, body, type);
        domainValidator.validate(message);
        List<Long> recipientIds = List.copyOf(new LinkedHashSet<>(audience.recipientIds()));
        return messageRepository.save(message)
                .flatMap(saved -> recipientRepository.saveAll(
                                recipientIds.stream().map(id -> validatedRecipient(saved.id(), id)).toList())
                        .count()
                        .map(count -> toResponse(saved, count.intValue())))
                .as(transactionalOperator::transactional)
                // после коммита: мгновенная доставка онлайн-получателям (Kafka -> SSE)
                .flatMap(response -> notifications.announce(response, recipientIds).thenReturn(response));
    }

    private Mono<MessageEntity> requireParticipant(MessageEntity message, AuthenticatedUser actor) {
        if (actor.isSupervisor() || message.senderId().equals(actor.id())) {
            return Mono.just(message);
        }
        return recipientRepository.findByMessageIdAndUserId(message.id(), actor.requireId())
                .map(recipient -> message)
                .switchIfEmpty(Mono.error(new AccessDeniedException("Сообщение доступно только отправителю и получателям")));
    }

    private RecipientEntity validatedRecipient(Long messageId, Long userId) {
        RecipientEntity recipient = new RecipientEntity(messageId, userId);
        domainValidator.validate(recipient);
        return recipient;
    }

    private Mono<MessageEntity> requireMessage(Long id) {
        return messageRepository.findById(id)
                .switchIfEmpty(Mono.error(new NotFoundException("Сообщение id=" + id + " не найдено")));
    }

    private MessageResponse toResponse(MessageEntity message, int count) {
        return new MessageResponse(message.id(), message.senderId(), message.senderName(), message.subject(),
                message.body(), message.type(), message.createdAt(), count);
    }

    private InboxItemResponse toInbox(MessageEntity message, RecipientEntity recipient) {
        return new InboxItemResponse(message.id(), message.senderId(), message.senderName(), message.subject(),
                message.body(), message.type(), message.createdAt(), recipient.read(), recipient.readAt());
    }
}
