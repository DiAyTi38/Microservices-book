package com.pandora.fine.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.fine.common.ApiErrorResponse;
import com.pandora.fine.security.InternalApiKeyFilter;
import com.pandora.fine.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final InternalApiKeyFilter internalApiKeyFilter;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            String errorCode = (String) request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTR);
                            if (errorCode == null) {
                                errorCode = "UNAUTHORIZED";
                            }
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(
                                    response.getWriter(),
                                    ApiErrorResponse.of(
                                            HttpStatus.UNAUTHORIZED.value(),
                                            errorCode,
                                            "Authentication is required to access this resource",
                                            request.getRequestURI()
                                    )
                            );
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(
                                    response.getWriter(),
                                    ApiErrorResponse.of(
                                            HttpStatus.FORBIDDEN.value(),
                                            "FORBIDDEN",
                                            "You do not have permission to perform this action",
                                            request.getRequestURI()
                                    )
                            );
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/fines/policy")
                        .hasAnyRole("INTERNAL", "READER", "LIBRARIAN", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/fines/patron/*", "/api/fines/patron/*/**")
                        .hasAnyRole("INTERNAL", "READER", "LIBRARIAN", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/fines/settle-return", "/api/fines/settle-lost", "/api/fines/calculate")
                        .hasAnyRole("INTERNAL", "LIBRARIAN", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/fines/revert-settlement/*")
                        .hasRole("INTERNAL")
                        .requestMatchers(HttpMethod.PATCH, "/api/fines/patron/*/snapshot")
                        .hasRole("INTERNAL")
                        .requestMatchers(HttpMethod.POST, "/api/fines/*/pay", "/api/fines/pay-batch", "/api/fines/*/waive",
                                "/api/fines/patrons/summary", "/api/fines/jobs/**")
                        .hasAnyRole("LIBRARIAN", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/fines/dashboard-stats", "/api/fines/jobs/**",
                                "/api/fines", "/api/fines/*")
                        .hasAnyRole("LIBRARIAN", "ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(internalApiKeyFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(jwtAuthenticationFilter, InternalApiKeyFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Internal-Secret"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
