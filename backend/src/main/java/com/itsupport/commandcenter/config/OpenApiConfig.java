package com.itsupport.commandcenter.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI description served by Springdoc at {@code /api/docs} (UI at {@code /api/docs/ui}).
 * It is enabled only in the {@code local} profile until authentication exists (TASK-011); after
 * that it is served to authenticated users outside {@code local} (APPLICATION_ARCHITECTURE.md §5).
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    public OpenAPI commandCenterOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Personal IT Support Command Center API")
                .version("v1")
                .description("REST API of the command center. Every error is an RFC 9457 problem "
                        + "(application/problem+json) with type, title, status, detail, instance, "
                        + "traceId and, for invalid input, errors[]."));
    }
}
