package com.pandora.fine.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "TestJwtSecretKey_MustBeAtLeast_32_Bytes_Long_2026!";

    @Test
    void shouldParseValidTokenMatchingIdentityServiceClaims() {
        JwtService jwtService = new JwtService(SECRET);
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .subject("reader1")
                .claim("userId", 2)
                .claim("role", "READER")
                .claim("cardNumber", "PDR-2026-0001")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(key)
                .compact();

        UserPrincipal principal = jwtService.parseToken(token);

        assertThat(principal.id()).isEqualTo(2L);
        assertThat(principal.username()).isEqualTo("reader1");
        assertThat(principal.role()).isEqualTo(RoleName.READER);
        assertThat(principal.cardNumber()).isEqualTo("PDR-2026-0001");
        assertThat(principal.isReader()).isTrue();
    }

    @Test
    void shouldRejectExpiredToken() {
        JwtService jwtService = new JwtService(SECRET);
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String expiredToken = Jwts.builder()
                .subject("reader1")
                .claim("userId", 2)
                .claim("role", "READER")
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(3600)))
                .signWith(key)
                .compact();

        assertThatThrownBy(() -> jwtService.parseToken(expiredToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void shouldRejectShortJwtSecretOnStartup() {
        assertThatThrownBy(() -> new JwtService("too-short"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
