package com.itsupport.commandcenter;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.time.Clock;
import java.time.ZoneOffset;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Full application context on a PostgreSQL Testcontainer: Flyway migrates the schema and
 * Hibernate validates the mapped entities against it ({@code ddl-auto=validate}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CommandCenterApplicationTests {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    private final MockMvc mockMvc;
    private final Flyway flyway;
    private final Clock clock;
    private final UuidGenerator uuidGenerator;

    @Autowired
    CommandCenterApplicationTests(MockMvc mockMvc, Flyway flyway, Clock clock, UuidGenerator uuidGenerator) {
        this.mockMvc = mockMvc;
        this.flyway = flyway;
        this.clock = clock;
        this.uuidGenerator = uuidGenerator;
    }

    @Test
    void contextLoads() {
        // Fails if the application context cannot start (including Hibernate schema validation).
    }

    @Test
    void flywayMigratesTheVendorSchemaAtStartup() {
        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().pending()).isEmpty();
    }

    @Test
    void sharedKernelBeansAreAvailable() {
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(uuidGenerator.next().version()).isEqualTo(7);
    }

    @Test
    void healthEndpointReportsUpWithoutDetails() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    /** Outside the local profile the docs are neither public nor served (TASK-012: deny by default). */
    @Test
    void openApiIsOffOutsideTheLocalProfile() throws Exception {
        mockMvc.perform(get("/api/docs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:unauthorized"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get("/api/docs/ui")).andExpect(status().isUnauthorized());
    }

    /** Anonymous callers are stopped by the filter chain before any actuator endpoint is reached. */
    @Test
    void otherActuatorEndpointsAreNotExposed() throws Exception {
        mockMvc.perform(get("/api/v1/env")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/beans")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isUnauthorized());
    }
}
