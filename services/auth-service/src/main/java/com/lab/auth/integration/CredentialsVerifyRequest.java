package com.lab.auth.integration;

public record CredentialsVerifyRequest(String username, String password) {
    @Override
    public String toString() {
        return "CredentialsVerifyRequest[username=" + username + ", password=***]";
    }
}
