package com.pandora.identity.dto;

import com.pandora.identity.domain.RoleName;

public record AuthResponse(
        String accessToken,
        String tokenType,
        Long userId,
        String username,
        String fullName,
        String email,
        RoleName role,
        String cardNumber
) {
}
