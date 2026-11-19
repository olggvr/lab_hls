package com.lab.assignment.integration;

import com.lab.assignment.exception.DownstreamUnavailableException;
import com.lab.common.web.RemoteErrors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreaker;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class UserClient {
    private final WebClient webClient;
    private final ReactiveCircuitBreaker circuitBreaker;

    public UserClient(WebClient.Builder builder,
                      @Qualifier("userDirectoryCircuitBreaker") ReactiveCircuitBreaker circuitBreaker) {
        this.webClient = builder.clone().baseUrl("http://user-service/internal/directory").build();
        this.circuitBreaker = circuitBreaker;
    }

    public Mono<AssignmentReferenceResponse> resolveAssignment(AssignmentReferenceRequest request) {
        return execute(webClient.post().uri("/assignment").bodyValue(request).retrieve()
                .onStatus(RemoteErrors.clientError(), RemoteErrors.rejected())
                .bodyToMono(AssignmentReferenceResponse.class));
    }

    public Mono<StudentReferenceResponse> resolveStudent(StudentReferenceRequest request) {
        return execute(webClient.post().uri("/student").bodyValue(request).retrieve()
                .onStatus(RemoteErrors.clientError(), RemoteErrors.rejected())
                .bodyToMono(StudentReferenceResponse.class));
    }

    public Mono<AccessScopeResponse> accessScope(Long userId) {
        return execute(webClient.get().uri("/access-scope/{userId}", userId).retrieve()
                .onStatus(RemoteErrors.clientError(), RemoteErrors.rejected())
                .bodyToMono(AccessScopeResponse.class));
    }

    private <T> Mono<T> execute(Mono<T> call) {
        return circuitBreaker.run(call, RemoteErrors.fallback(
                failure -> new DownstreamUnavailableException("User Service временно недоступен")));
    }
}
