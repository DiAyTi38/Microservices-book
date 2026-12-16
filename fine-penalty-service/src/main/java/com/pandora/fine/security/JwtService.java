package com.pandora.fine.security;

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
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("app.security.jwt-secret must be at least 32 bytes for HS256");
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    public UserPrincipal parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String username = claims.getSubject();
        Object userIdClaim = claims.get("userId");
        String roleClaim = claims.get("role", String.class);
        String cardNumber = claims.get("cardNumber", String.class);

        if (username == null || userIdClaim == null || roleClaim == null) {
            throw new JwtException("Missing required JWT claims (sub, userId, role)");
        }

        Long userId = (userIdClaim instanceof Number n)
                ? n.longValue()
                : Long.parseLong(userIdClaim.toString());

        RoleName role;
        try {
            role = RoleName.valueOf(roleClaim);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Unsupported role claim: " + roleClaim, ex);
        }

        return new UserPrincipal(userId, username, role, cardNumber);
    }
}
