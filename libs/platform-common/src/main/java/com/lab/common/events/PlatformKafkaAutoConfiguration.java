package com.lab.common.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Общая конфигурация Kafka: публикатор событий, создание топиков с репликацией
 * и обработка ошибок консьюмеров (3 повтора, затем Dead Letter Topic {@code <topic>.DLT}).
 */
@AutoConfiguration(after = {KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
@ConditionalOnClass(KafkaTemplate.class)
@EnableConfigurationProperties(KafkaTopicsProperties.class)
public class PlatformKafkaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    EventReader eventReader(ObjectMapper objectMapper) {
        return new EventReader(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(KafkaTemplate.class)
    DomainEventPublisher domainEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        return new DomainEventPublisher(kafkaTemplate, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    @ConditionalOnBean(KafkaTemplate.class)
    CommonErrorHandler platformKafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3L));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }

    @Bean
    @ConditionalOnProperty(name = "app.kafka.topics.create", havingValue = "true", matchIfMissing = true)
    KafkaAdmin.NewTopics platformTopics(KafkaTopicsProperties properties) {
        String minIsr = String.valueOf(properties.minInsyncReplicas());
        return new KafkaAdmin.NewTopics(
                java.util.stream.Stream.of(Topics.USER_EVENTS, Topics.ASSIGNMENT_EVENTS, Topics.GRADE_EVENTS,
                                Topics.FILE_EVENTS, Topics.NOTIFICATION_EVENTS)
                        .map(name -> TopicBuilder.name(name)
                                .partitions(properties.partitions())
                                .replicas(properties.replicationFactor())
                                .config("min.insync.replicas", minIsr)
                                .build())
                        .toArray(org.apache.kafka.clients.admin.NewTopic[]::new));
    }
}
