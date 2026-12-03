package com.lab.message.integration;

import com.lab.common.web.RemoteErrors;
import com.lab.message.exception.DownstreamUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreaker;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Component
public class UserClient {
    private final WebClient webClient;
    private final ReactiveCircuitBreaker circuitBreaker;

    public UserClient(WebClient.Builder builder,
                      @Qualifier("userDirectoryCircuitBreaker") ReactiveCircuitBreaker circuitBreaker) {
        this.webClient = builder.clone().baseUrl("http://user-service/internal/directory").build();
        this.circuitBreaker = circuitBreaker;
    }

    public Mono<AudienceResponse> resolveDirect(DirectAudienceRequest request) {
        return execute("POST /direct " + request, webClient.post().uri("/direct").bodyValue(request).retrieve()
                .onStatus(RemoteErrors.clientError(), RemoteErrors.rejected())
                .bodyToMono(AudienceResponse.class));
    }

    public Mono<AudienceResponse> resolveBroadcast(BroadcastAudienceRequest request) {
        return execute("POST /broadcast " + request, webClient.post().uri("/broadcast").bodyValue(request).retrieve()
                .onStatus(RemoteErrors.clientError(), RemoteErrors.rejected())
                .bodyToMono(AudienceResponse.class));
    }

    /**
     * Circuit Breaker + подробный лог: что вызвали, сколько ждали, чем закончилось и почему.
     */
    private <T> Mono<T> execute(String call, Mono<T> request) {
        return Mono.defer(() -> {
            long started = System.nanoTime();
            log.debug("user-service {} -> старт", call);
            return circuitBreaker.run(request, RemoteErrors.fallback(failure -> {
                        log.error("user-service {} -> НЕДОСТУПЕН через {} мс. Причина: {}",
                                call, elapsedMs(started), describe(failure), failure);
                        return new DownstreamUnavailableException("User Service временно недоступен", failure);
                    }))
                    .doOnSuccess(result -> log.debug("user-service {} -> OK за {} мс: {}", call, elapsedMs(started), result));
        });
    }

    private static long elapsedMs(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }

    /** Цепочка причин в одну строку: TimeoutException <- ... */
    static String describe(Throwable failure) {
        StringBuilder chain = new StringBuilder();
        for (Throwable t = failure; t != null && chain.length() < 1000; t = t.getCause()) {
            if (!chain.isEmpty()) {
                chain.append(" <- ");
            }
            chain.append(t.getClass().getName()).append(": ").append(t.getMessage());
            if (t.getCause() == t) {
                break;
            }
        }
        return chain.toString();
    }
}
