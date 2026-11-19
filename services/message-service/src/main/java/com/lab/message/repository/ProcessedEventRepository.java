package com.lab.message.repository;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Журнал обработанных событий Kafka. Вставка с ON CONFLICT DO NOTHING возвращает 0 для повтора —
 * так повторная доставка (at-least-once) не создаёт дубль уведомления.
 */
@Repository
public class ProcessedEventRepository {

    private final DatabaseClient databaseClient;

    public ProcessedEventRepository(DatabaseClient databaseClient) {
        this.databaseClient = databaseClient;
    }

    /** @return true, если событие обрабатывается впервые */
    public Mono<Boolean> markProcessed(String eventId) {
        return databaseClient.sql("INSERT INTO processed_events (event_id, processed_at) VALUES (:id, now()) "
                        + "ON CONFLICT (event_id) DO NOTHING")
                .bind("id", eventId)
                .fetch()
                .rowsUpdated()
                .map(rows -> rows > 0);
    }
}
