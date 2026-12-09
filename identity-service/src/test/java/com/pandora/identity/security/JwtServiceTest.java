package com.pandora.identity.security;

import com.pandora.identity.domain.RoleName;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    @Test
    void generateAndParseToken_preservesClaims() {
        SecurityProperties props = new SecurityProperties();
        props.setJwtSecret("TestJwtSecretKey_MustBeAtLeast_32Bytes_Long_2026!");
        props.setJwtExpirationMs(60000L);

        JwtService jwtService = new JwtService(props);
        UserPrincipal principal = new UserPrincipal(
                7L, "librarian", "", "Head Librarian", "lib@pandora.local", RoleName.LIBRARIAN);

        String token = jwtService.generateToken(principal, "PDR-2026-0001");
        assertTrue(jwtService.isTokenValid(token));

        Claims claims = jwtService.parseClaims(token);
        assertEquals("librarian", claims.getSubject());
        assertEquals(7, claims.get("userId", Integer.class));
        assertEquals("LIBRARIAN", claims.get("role", String.class));
        assertEquals("PDR-2026-0001", claims.get("cardNumber", String.class));
    }

    @Test
    void isTokenValid_returnsFalseForTamperedToken() {
        SecurityProperties props = new SecurityProperties();
        props.setJwtSecret("TestJwtSecretKey_MustBeAtLeast_32Bytes_Long_2026!");
        JwtService jwtService = new JwtService(props);

        assertFalse(jwtService.isTokenValid("invalid.jwt.token"));
    }
}
