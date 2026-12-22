package com.pandora.borrowing.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.borrowing.exception.DownstreamServiceException;
import com.pandora.borrowing.security.InternalApiKeyFilter;
import feign.RequestInterceptor;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.InputStream;

@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor internalSecretFeignInterceptor(
            @Value("${app.security.internal-api-secret}") String internalSecret
    ) {
        return template -> template.header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, internalSecret);
    }

    @Bean
    public ErrorDecoder customFeignErrorDecoder(ObjectMapper objectMapper) {
        return (methodKey, response) -> {
            String serviceName = extractServiceName(methodKey);
            int status = response.status();
            String errorCode = "DOWNSTREAM_ERROR";
            String message = "Downstream call failed (" + serviceName + ", HTTP " + status + ")";

            if (response.body() != null) {
                try (InputStream is = response.body().asInputStream()) {
                    JsonNode root = objectMapper.readTree(is);
                    if (root != null) {
                        if (root.hasNonNull("errorCode")) {
                            errorCode = root.get("errorCode").asText();
                        }
                        if (root.hasNonNull("message")) {
                            message = root.get("message").asText();
                        }
                    }
                } catch (IOException ignored) {
                    // Fall back to default message if downstream response is not JSON
                }
            }
            return new DownstreamServiceException(serviceName, status, errorCode, message);
        };
    }

    private String extractServiceName(String methodKey) {
        if (methodKey == null) {
            return "unknown-service";
        }
        int hashIdx = methodKey.indexOf('#');
        return hashIdx > 0 ? methodKey.substring(0, hashIdx) : methodKey;
    }
}
