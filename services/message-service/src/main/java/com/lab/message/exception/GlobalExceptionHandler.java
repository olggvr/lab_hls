package com.lab.message.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import com.lab.common.web.DownstreamRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.time.LocalDateTime;
import java.util.stream.Collectors;
import reactor.core.publisher.Mono;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Mono<ApiError> notFound(NotFoundException ex, ServerHttpRequest request) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    Mono<ApiError> forbidden(AccessDeniedException ex, ServerHttpRequest request) {
        return build(HttpStatus.FORBIDDEN, ex.getMessage(), request);
    }

    @ExceptionHandler(DownstreamRejectedException.class)
    Mono<ResponseEntity<ApiError>> rejected(DownstreamRejectedException ex, ServerHttpRequest request) {
        HttpStatus status = HttpStatus.resolve(ex.status()) == null ? HttpStatus.BAD_REQUEST : HttpStatus.valueOf(ex.status());
        return build(status, ex.getMessage(), request).map(body -> ResponseEntity.status(status).body(body));
    }

    @ExceptionHandler(DownstreamUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Mono<ApiError> unavailable(DownstreamUnavailableException ex, ServerHttpRequest request) {
        log.error("503 на {} {}: {}", request.getMethod(), request.getPath().value(), ex.getMessage(), ex.getCause());
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request);
    }

    @ExceptionHandler(WebExchangeBindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Mono<ApiError> invalid(WebExchangeBindException ex, ServerHttpRequest request) {
        return build(HttpStatus.BAD_REQUEST, "Ошибка валидации запроса", request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Mono<ApiError> invalidParameter(HandlerMethodValidationException ex, ServerHttpRequest request) {
        String message = ex.getAllErrors().stream()
                .map(MessageSourceResolvable::getDefaultMessage)
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, "Ошибка валидации параметров: " + message, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Mono<ApiError> invalidDomain(ConstraintViolationException ex, ServerHttpRequest request) {
        return build(HttpStatus.BAD_REQUEST, "Ошибка валидации доменной модели: " + ex.getMessage(), request);
    }

    /** Всё непредвиденное — 500 со стектрейсом в логе (раньше такие ошибки терялись). */
    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    Mono<ApiError> unauthorized(org.springframework.security.core.AuthenticationException ex, ServerHttpRequest request) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    Mono<ResponseEntity<ApiError>> unexpected(Exception ex, ServerHttpRequest request) {
        if (ex instanceof org.springframework.web.server.ResponseStatusException rse) {
            // 404/405/415 и т.п. от самого WebFlux — не 500
            HttpStatus status = HttpStatus.resolve(rse.getStatusCode().value());
            HttpStatus resolved = status == null ? HttpStatus.BAD_REQUEST : status;
            return build(resolved, rse.getReason(), request).map(body -> ResponseEntity.status(resolved).body(body));
        }
        log.error("500 на {} {}", request.getMethod(), request.getPath().value(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request)
                .map(body -> ResponseEntity.internalServerError().body(body));
    }

    private Mono<ApiError> build(HttpStatus status, String message, ServerHttpRequest request) {
        return Mono.just(new ApiError(
                LocalDateTime.now(), status.value(), status.getReasonPhrase(), message, request.getPath().value()));
    }
}
