package com.pandora.identity.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.identity.config.TimeConfig;
import com.pandora.identity.dto.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Authenticates internal microservice-to-microservice calls (e.g. Feign & Cron jobs)
 * via the X-Internal-Secret header using constant-time comparison.
 */
@Component
@RequiredArgsConstructor
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";

    private final SecurityProperties securityProperties;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String providedSecret = request.getHeader(INTERNAL_SECRET_HEADER);
        if (providedSecret == null || providedSecret.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String expectedSecret = securityProperties.getInternalApiSecret();
        if (expectedSecret == null || expectedSecret.isBlank() || !constantTimeEquals(providedSecret, expectedSecret)) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiErrorResponse error = new ApiErrorResponse(
                    OffsetDateTime.now(TimeConfig.VN_ZONE),
                    HttpStatus.UNAUTHORIZED.value(),
                    "INVALID_INTERNAL_SECRET",
                    "Invalid internal service credential",
                    request.getRequestURI(),
                    null
            );
            objectMapper.writeValue(response.getWriter(), error);
            return;
        }

        UsernamePasswordAuthenticationToken internalAuth = new UsernamePasswordAuthenticationToken(
                "internal-service",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_INTERNAL"))
        );
        SecurityContextHolder.getContext().setAuthentication(internalAuth);
        filterChain.doFilter(request, response);
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
