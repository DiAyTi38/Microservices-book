package com.pandora.notification.security;

import java.security.Principal;

public record UserPrincipal(
        Long id,
        String username,
        RoleName role,
        String cardNumber
) implements Principal {

    @Override
    public String getName() {
        return username;
    }

    public boolean isReader() {
        return role == RoleName.READER;
    }
}
