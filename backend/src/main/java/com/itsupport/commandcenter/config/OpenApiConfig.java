package com.itsupport.commandcenter.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI description served by Springdoc at {@code /api/docs} (UI at {@code /api/docs/ui}).
 * Springdoc is enabled only in the {@code local} profile, where the docs are also public
 * ({@code app.security.public-api-docs}). Operations require the Bearer access token (ADR-019).
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI commandCenterOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Personal IT Support Command Center API")
                        .version("v1")
                        .description("REST API of the command center. Every error is an RFC 9457 problem "
                                + "(application/problem+json) with type, title, status, detail, instance, "
                                + "traceId and, for invalid input, errors[]. Requests carry the ES256 access "
                                + "token as 'Authorization: Bearer'; sign-in, refresh and sign-out use the "
                                + "HttpOnly refresh cookie."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
