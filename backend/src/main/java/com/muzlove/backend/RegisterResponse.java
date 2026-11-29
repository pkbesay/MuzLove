package com.muzlove.backend;

import java.time.Instant;

public record RegisterResponse(
        Long id,
        String name,
        String username,
        String email,
        Instant createdAt
) {
}
