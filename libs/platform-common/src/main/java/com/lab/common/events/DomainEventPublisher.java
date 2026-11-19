package com.lab.common.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Публикует события в Kafka в виде JSON. Producer настроен с acks=all и идемпотентностью,
 * поэтому подтверждённое событие записано минимум в min.insync.replicas брокеров.
 */
public class DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(DomainEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public DomainEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public static String newEventId() {
        return UUID.randomUUID().toString();
    }

    public CompletableFuture<Void> publish(String topic, Object key, Object event) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Не удалось сериализовать событие", ex));
        }
        return kafkaTemplate.send(topic, String.valueOf(key), payload)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Kafka: событие не отправлено в {} (key={})", topic, key, error);
                    } else {
                        log.debug("Kafka: {} -> partition {} offset {}", topic,
                                result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                    }
                })
                .thenApply(result -> null);
    }

    public Mono<Void> publishReactive(String topic, Object key, Object event) {
        return Mono.defer(() -> Mono.fromFuture(publish(topic, key, event)));
    }
}
