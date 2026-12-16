package com.pandora.notification.config;

import com.pandora.notification.security.InternalApiKeyFilter;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor internalSecretFeignInterceptor(
            @Value("${app.security.internal-api-secret}") String internalSecret) {
        return template -> template.header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, internalSecret);
    }
}
