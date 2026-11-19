package com.lab.grades.integration;

import com.lab.grades.exception.DownstreamUnavailableException;
import org.springframework.stereotype.Component;

@Component
public class AccessScopeClientFallback implements AccessScopeClient {
    @Override
    public AccessScopeResponse accessScope(Long userId) {
        throw new DownstreamUnavailableException("User Service временно недоступен");
    }
}
