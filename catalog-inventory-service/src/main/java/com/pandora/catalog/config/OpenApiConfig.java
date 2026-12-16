package com.pandora.catalog.config;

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
    public OpenAPI catalogOpenApi() {
        final String bearerScheme = "bearerAuth";
        final String internalScheme = "internalSecret";

        return new OpenAPI()
                .info(new Info()
                        .title("Pandora Library — Catalog & Inventory Service (S2)")
                        .version("1.1.0")
                        .description("Book Titles, Authors, Categories, DDC Classification, Shelf Locations & Physical Copy Barcodes (Dev 2)"))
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
