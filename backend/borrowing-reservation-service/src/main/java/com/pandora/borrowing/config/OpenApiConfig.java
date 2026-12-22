package com.pandora.borrowing.config;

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
    public OpenAPI borrowingOpenApi() {
        final String bearerScheme = "bearerAuth";
        final String internalScheme = "internalSecret";

        return new OpenAPI()
                .info(new Info()
                        .title("Pandora Library — Borrowing Service (S3)")
                        .version("1.1.0")
                        .description("Circulation Desk Check-out/Check-in, Online Renewal, and Overdue/Due-Soon Feeds (Dev 3)"))
                .addSecurityItem(new SecurityRequirement()
                        .addList(bearerScheme)
                        .addList(internalScheme))
                .components(new Components()
                        .addSecuritySchemes(bearerScheme, new SecurityScheme()
                                .name("Authorization")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT"))
                        .addSecuritySchemes(internalScheme, new SecurityScheme()
                                .name("X-Internal-Secret")
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)));
    }
}
