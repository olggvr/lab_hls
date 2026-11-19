package com.lab.common.events;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Параметры создаваемых топиков. По умолчанию — кластер из 3 брокеров:
 * replication.factor=3 и min.insync.replicas=2 (переживает отказ одного брокера без потери записей).
 */
@ConfigurationProperties("app.kafka.topics")
public record KafkaTopicsProperties(Boolean create, Integer partitions, Integer replicationFactor,
                                    Integer minInsyncReplicas) {
    public KafkaTopicsProperties {
        create = create == null || create;
        partitions = partitions == null ? 3 : partitions;
        replicationFactor = replicationFactor == null ? 3 : replicationFactor;
        minInsyncReplicas = minInsyncReplicas == null ? 2 : minInsyncReplicas;
    }
}
