package com.lab.common.web;

import org.springframework.http.HttpStatusCode;
import org.springframework.web.reactive.function.client.ClientResponse;
import reactor.core.publisher.Mono;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Помощники для WebClient: 4xx другого сервиса -> {@link DownstreamRejectedException} с исходным сообщением.
 */
public final class RemoteErrors {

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
        return failure -> failure instanceof DownstreamRejectedException
                ? Mono.<T>error(failure)
                : Mono.<T>error(unavailable.apply(failure));
    }
}
