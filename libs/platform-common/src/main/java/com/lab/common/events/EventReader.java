package com.lab.common.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Десериализует JSON-события. Ошибка формата — {@link IllegalArgumentException}: такое сообщение
 * бессмысленно повторять, обработчик ошибок сразу отправит его в DLT.
 */
public class EventReader {

    private final ObjectMapper objectMapper;

    public EventReader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Некорректное событие " + type.getSimpleName() + ": " + ex.getMessage(), ex);
        }
    }
}
