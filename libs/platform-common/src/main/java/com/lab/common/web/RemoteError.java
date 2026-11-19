package com.lab.common.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Тело ошибки другого сервиса (формат ApiError) — нужно только поле message.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RemoteError(Integer status, String message) {
}
