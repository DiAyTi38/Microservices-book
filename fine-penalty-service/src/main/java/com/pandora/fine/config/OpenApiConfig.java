package com.pandora.fine.config;

import com.pandora.fine.security.InternalApiKeyFilter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI finePenaltyOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Pandora Library — Fine & Penalty Service (S4)")
                        .version("1.1.0")
                        .description("Overdue fine calculation (3-day grace, 5,000 VND/day, 90-day cap = 450,000 VND), "
                                + "synchronous return settlement, midnight overdue scanner cron, cashier payment, "
                                + "and safe card lock/unlock integration."))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .name("Authorization")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT"))
                        .addSecuritySchemes("internalApiKey", new SecurityScheme()
                                .name(InternalApiKeyFilter.INTERNAL_SECRET_HEADER)
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)));
    }
}
