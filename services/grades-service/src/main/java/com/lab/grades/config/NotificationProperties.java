package com.lab.grades.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Настройка из Config Server, которая меняется «на лету» без перезапуска:
 * правка в config-repo -> {@code POST /actuator/busrefresh} на config-server -> событие
 * RefreshRemoteApplicationEvent по Kafka (Spring Cloud Bus) -> бин перепривязывается.
 * Класс изменяемый (JavaBean), чтобы ConfigurationPropertiesRebinder мог обновить значения.
 */
@Component
@ConfigurationProperties("app.notifications")
public class NotificationProperties {

    private boolean enabled = true;

    public boolean enabled() {
        return enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
