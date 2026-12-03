package com.lab.common.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.reactive.function.client.ClientResponse;
import reactor.core.publisher.Mono;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Помощники для WebClient: 4xx другого сервиса -> {@link DownstreamRejectedException} с исходным сообщением.
 */
public final class RemoteErrors {

    private static final Logger log = LoggerFactory.getLogger(RemoteErrors.class);

    private RemoteErrors() {
    }

    public static Predicate<HttpStatusCode> clientError() {
        return HttpStatusCode::is4xxClientError;
    }

    public static Function<ClientResponse, Mono<? extends Throwable>> rejected() {
        return response -> response.bodyToMono(RemoteError.class)
                .map(body -> body.message() == null ? "Запрос отклонён" : body.message())
                .onErrorResume(error -> Mono.just("Запрос отклонён"))
                .defaultIfEmpty("Запрос отклонён")
                .map(message -> new DownstreamRejectedException(response.statusCode().value(), message));
    }

    /**
     * Fallback для Circuit Breaker: отказ -> «сервис недоступен», отклонение 4xx пробрасывается как есть.
     */
    public static <T> Function<Throwable, Mono<T>> fallback(Function<Throwable, ? extends RuntimeException> unavailable) {
        return failure -> {
            if (failure instanceof DownstreamRejectedException) {
                return Mono.<T>error(failure);
            }
            log.warn("Межсервисный вызов не удался: {}: {}", failure.getClass().getSimpleName(), failure.getMessage());
            return Mono.<T>error(unavailable.apply(failure));
        };
    }
}
