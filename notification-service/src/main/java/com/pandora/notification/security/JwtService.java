package com.pandora.notification.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Slf4j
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

    public Optional<UserPrincipal> parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String username = claims.getSubject();
            Long userId = extractLongClaim(claims.get("userId"));
            String rawRole = claims.get("role", String.class);
            String cardNumber = claims.get("cardNumber", String.class);

            if (username == null || userId == null || rawRole == null) {
                log.debug("JWT missing required claims (sub/userId/role)");
                return Optional.empty();
            }

            String normalizedRole = rawRole.trim().toUpperCase(Locale.ROOT);
            if (normalizedRole.startsWith("ROLE_")) {
                normalizedRole = normalizedRole.substring("ROLE_".length());
            }

            RoleName role = RoleName.valueOf(normalizedRole);
            if (role == RoleName.INTERNAL) {
                log.warn("Rejected JWT attempting to claim INTERNAL role");
                return Optional.empty();
            }

            return Optional.of(new UserPrincipal(userId, username, role, cardNumber));
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Invalid JWT token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private Long extractLongClaim(Object claim) {
        if (claim instanceof Number number) {
            return number.longValue();
        }
        if (claim instanceof String str && !str.isBlank()) {
            return Long.parseLong(str.trim());
        }
        return null;
    }
}
