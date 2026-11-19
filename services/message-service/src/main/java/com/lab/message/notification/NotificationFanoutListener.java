package com.lab.message.notification;

import com.lab.common.events.EventReader;
import com.lab.common.events.NotificationEvent;
import com.lab.common.events.Topics;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Уникальная consumer group на инстанс ({@code app.notifications.instance-group} = message-sse-${random.uuid})
 * + auto.offset.reset=latest: каждый инстанс получает все новые уведомления и не перечитывает старые.
 */
@Component
@RequiredArgsConstructor
public class NotificationFanoutListener {

    private final EventReader reader;
    private final NotificationHub hub;

    @KafkaListener(topics = Topics.NOTIFICATION_EVENTS,
            groupId = "${app.notifications.instance-group:message-sse-${random.uuid}}",
            properties = "auto.offset.reset=latest")
    public void onNotification(String payload) {
        hub.publish(reader.read(payload, NotificationEvent.class));
    }
}
