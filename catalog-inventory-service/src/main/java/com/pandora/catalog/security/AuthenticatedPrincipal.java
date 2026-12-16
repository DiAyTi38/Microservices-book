package com.pandora.catalog.security;

public record AuthenticatedPrincipal(
        Long userId,
        String username,
        RoleName role,
        String cardNumber
) {
    public boolean isStaff() {
        return role == RoleName.LIBRARIAN || role == RoleName.ADMIN;
    }
}
