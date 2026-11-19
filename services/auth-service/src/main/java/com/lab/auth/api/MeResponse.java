package com.lab.auth.api;

import java.util.Set;

public record MeResponse(Long userId, String username, Set<String> roles) {
}
