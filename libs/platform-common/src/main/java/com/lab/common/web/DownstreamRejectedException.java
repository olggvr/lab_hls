package com.lab.common.web;

/**
 * Другой сервис ответил ошибкой клиента (4xx): запрос некорректен или запрещён по бизнес-правилам.
 * Это НЕ отказ сервиса, поэтому Circuit Breaker его игнорирует
 * ({@code resilience4j...ignore-exceptions}), а клиент получает исходный статус и сообщение.
 */
public class DownstreamRejectedException extends RuntimeException {

    private final int status;

    public DownstreamRejectedException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
