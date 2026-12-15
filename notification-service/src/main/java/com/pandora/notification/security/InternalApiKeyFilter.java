package com.pandora.notification.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.notification.common.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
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
import java.util.List;

@Slf4j
@Component
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";

    private final byte[] expectedSecretBytes;
    private final ObjectMapper objectMapper;

    public InternalApiKeyFilter(
            @Value("${app.security.internal-api-secret}") String internalApiSecret,
            ObjectMapper objectMapper) {
        this.expectedSecretBytes = internalApiSecret.getBytes(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String providedSecret = request.getHeader(INTERNAL_SECRET_HEADER);
        if (providedSecret != null) {
            byte[] providedBytes = providedSecret.getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expectedSecretBytes, providedBytes)) {
                log.warn("Rejected request with invalid {} header to {}", INTERNAL_SECRET_HEADER, request.getRequestURI());
                SecurityContextHolder.clearContext();
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                ApiErrorResponse error = ApiErrorResponse.of(
                        HttpStatus.UNAUTHORIZED.value(),
                        "INVALID_INTERNAL_SECRET",
                        "Invalid internal service secret",
                        request.getRequestURI()
                );
                objectMapper.writeValue(response.getWriter(), error);
                return;
            }

            UserPrincipal internalPrincipal = new UserPrincipal(0L, "internal-service", RoleName.INTERNAL, null);
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    internalPrincipal,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + RoleName.INTERNAL.name()))
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }
}
