package com.pandora.fine.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.security.InternalApiKeyFilter;
import feign.RequestInterceptor;
import feign.Response;
import feign.codec.ErrorDecoder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Slf4j
@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor internalSecretFeignInterceptor(
            @Value("${app.security.internal-api-secret}") String internalSecret) {
        return template -> template.header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, internalSecret);
    }

    @Bean
    public ErrorDecoder feignErrorDecoder(ObjectMapper objectMapper) {
        ErrorDecoder defaultDecoder = new ErrorDecoder.Default();
        return (String methodKey, Response response) -> {
            if ((response.status() == 422 || response.status() == 404) && response.body() != null) {
                try (InputStream is = response.body().asInputStream()) {
                    String body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                    String errorCode = extractErrorCode(objectMapper, body);
                    if (response.status() == 422 && (CardExpiredException.ERROR_CODE.equals(errorCode)
                            || body.contains(CardExpiredException.ERROR_CODE))) {
                        return new CardExpiredException("Member card is expired and cannot be reactivated");
                    }
                    if (response.status() == 404 && (CardNotFoundException.ERROR_CODE.equals(errorCode)
                            || body.contains(CardNotFoundException.ERROR_CODE))) {
                        return new CardNotFoundException("Member card not found in identity-service");
                    }
                } catch (IOException ex) {
                    log.warn("Failed to parse {} error body from {}: {}", response.status(), methodKey, ex.getMessage());
                }
            }
            return defaultDecoder.decode(methodKey, response);
        };
    }

    private String extractErrorCode(ObjectMapper objectMapper, String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode codeNode = root.get("errorCode");
            return codeNode != null ? codeNode.asText() : null;
        } catch (IOException ignored) {
            return null;
        }
    }
}
