package com.lab.auth.integration;

import com.lab.auth.exception.DownstreamUnavailableException;
import org.springframework.stereotype.Component;

@Component
public class UserCredentialsClientFallback implements UserCredentialsClient {
    @Override
    public CredentialsVerifyResponse verify(CredentialsVerifyRequest request) {
        throw new DownstreamUnavailableException("User Service временно недоступен, вход невозможен");
    }
}
