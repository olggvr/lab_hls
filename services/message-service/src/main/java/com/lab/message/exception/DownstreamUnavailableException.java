package com.lab.message.exception;

public class DownstreamUnavailableException extends RuntimeException {
    public DownstreamUnavailableException(String message) { super(message); }

    /** cause — исходная ошибка (таймаут, нет инстанса в Eureka, 5xx, открытый Circuit Breaker) для логов. */
    public DownstreamUnavailableException(String message, Throwable cause) { super(message, cause); }
}
