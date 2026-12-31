package com.travel.auth.dto;

import com.travel.security.model.Role;
import java.util.UUID;

public record TokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        UUID userId,
        String username,
        Role role,
        String email) {}
