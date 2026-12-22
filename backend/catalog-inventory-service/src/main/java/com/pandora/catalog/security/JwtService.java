package com.pandora.catalog.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Service
public class JwtService {

    private final SecretKey signingKey;

    public JwtService(@Value("${app.security.jwt-secret}") String jwtSecret) {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("app.security.jwt-secret must be at least 32 bytes for HS256");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public AuthenticatedPrincipal parseAndValidate(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String username = claims.getSubject();
        Object userIdClaim = claims.get("userId");
        String roleClaim = claims.get("role", String.class);
        String cardNumber = claims.get("cardNumber", String.class);

        if (username == null || username.isBlank() || !(userIdClaim instanceof Number) || roleClaim == null) {
            throw new JwtException("Missing required JWT claims (sub, userId, role)");
        }

        RoleName role;
        try {
            role = RoleName.valueOf(roleClaim.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Unsupported role claim: " + roleClaim, ex);
        }

        if (role == RoleName.INTERNAL) {
            throw new JwtException("JWT token is not permitted to claim INTERNAL role");
        }

        return new AuthenticatedPrincipal(
                ((Number) userIdClaim).longValue(),
                username,
                role,
                cardNumber
        );
    }
}
