package com.pandora.fine.security;

public record UserPrincipal(
        Long id,
        String username,
        RoleName role,
        String cardNumber
) {
    public boolean isReader() {
        return role == RoleName.READER;
    }

    public boolean isStaff() {
        return role == RoleName.LIBRARIAN || role == RoleName.ADMIN;
    }
}
