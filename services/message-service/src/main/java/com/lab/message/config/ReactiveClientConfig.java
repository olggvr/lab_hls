package com.lab.message.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Configuration
public class ReactiveClientConfig {
    /**
     * WebClient с балансировкой через Eureka; запросы к /internal/** подписываются сервисным JWT.
     * Фильтр логирования стоит последним — видит уже реальный адрес инстанса после балансировщика.
     */
    @Bean
    @LoadBalanced
    WebClient.Builder loadBalancedWebClientBuilder(ExchangeFilterFunction serviceTokenExchangeFilter) {
        return WebClient.builder().filter(serviceTokenExchangeFilter).filter(httpLogging());
    }

    @Bean
    @Qualifier("userDirectoryCircuitBreaker")
    ReactiveCircuitBreaker userDirectoryCircuitBreaker(ReactiveCircuitBreakerFactory<?, ?> factory,
                                                       CircuitBreakerRegistry registry) {
        ReactiveCircuitBreaker breaker = factory.create("userDirectory");
        // экземпляр создаётся лениво, поэтому подписываемся и на уже созданные, и на будущие
        registry.getAllCircuitBreakers().forEach(ReactiveClientConfig::logEvents);
        registry.getEventPublisher().onEntryAdded(event -> logEvents(event.getAddedEntry()));
        return breaker;
    }

    /** Переходы CLOSED -> OPEN -> HALF_OPEN и каждая ошибка, которую Circuit Breaker засчитал. */
    private static void logEvents(CircuitBreaker breaker) {
        breaker.getEventPublisher()
                .onStateTransition(e -> log.warn("CircuitBreaker '{}': {} (failureRate={}%, slowCalls={}%)",
                        e.getCircuitBreakerName(), e.getStateTransition(),
                        breaker.getMetrics().getFailureRate(), breaker.getMetrics().getSlowCallRate()))
                .onError(e -> log.warn("CircuitBreaker '{}': ошибка за {} мс — {}: {}", e.getCircuitBreakerName(),
                        e.getElapsedDuration().toMillis(), e.getThrowable().getClass().getName(),
                        e.getThrowable().getMessage()))
                .onCallNotPermitted(e -> log.warn("CircuitBreaker '{}' OPEN: вызов отклонён без обращения к сервису",
                        e.getCircuitBreakerName()));
    }

    /** Метод, фактический URL (IP инстанса из Eureka), статус и время ответа. */
    private static ExchangeFilterFunction httpLogging() {
        return (request, next) -> {
            long started = System.nanoTime();
            return next.exchange(request)
                    .doOnNext(response -> log.info("HTTP {} {} -> {} за {} мс", request.method(), request.url(),
                            response.statusCode().value(), (System.nanoTime() - started) / 1_000_000))
                    .doOnError(error -> log.error("HTTP {} {} -> ошибка соединения за {} мс: {}: {}",
                            request.method(), request.url(), (System.nanoTime() - started) / 1_000_000,
                            error.getClass().getName(), error.getMessage()));
        };
    }
}
