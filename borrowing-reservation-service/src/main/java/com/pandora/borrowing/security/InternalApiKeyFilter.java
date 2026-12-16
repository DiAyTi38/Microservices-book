package com.pandora.borrowing.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.borrowing.dto.common.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

@Component
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final byte[] expectedSecretBytes;
    private final ObjectMapper objectMapper;

    public InternalApiKeyFilter(
            @Value("${app.security.internal-api-secret}") String expectedSecret,
            ObjectMapper objectMapper
    ) {
        this.expectedSecretBytes = expectedSecret.getBytes(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String providedSecret = request.getHeader(INTERNAL_SECRET_HEADER);
        if (providedSecret != null) {
            byte[] providedBytes = providedSecret.getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(providedBytes, expectedSecretBytes)) {
                writeUnauthorized(response, request.getRequestURI());
                return;
            }
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    "internal-service",
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_INTERNAL"))
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response, String path) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiErrorResponse error = new ApiErrorResponse(
                OffsetDateTime.now(VN_ZONE),
                HttpStatus.UNAUTHORIZED.value(),
                "INVALID_INTERNAL_SECRET",
                "Invalid X-Internal-Secret header",
                path,
                null
        );
        objectMapper.writeValue(response.getWriter(), error);
    }
}
