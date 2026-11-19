package com.lab.assignment.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreakerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class ReactiveClientConfig {
    /**
     * WebClient с балансировкой через Eureka; каждый запрос к /internal/** подписывается сервисным JWT.
     */
    @Bean
    @LoadBalanced
    WebClient.Builder loadBalancedWebClientBuilder(ExchangeFilterFunction serviceTokenExchangeFilter) {
        return WebClient.builder().filter(serviceTokenExchangeFilter);
    }

    @Bean
    @Qualifier("userDirectoryCircuitBreaker")
    ReactiveCircuitBreaker userDirectoryCircuitBreaker(ReactiveCircuitBreakerFactory<?, ?> factory) {
        return factory.create("userDirectory");
    }
}
