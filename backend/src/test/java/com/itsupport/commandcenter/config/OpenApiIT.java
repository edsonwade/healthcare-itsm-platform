package com.itsupport.commandcenter.config;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.itsupport.commandcenter.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Springdoc in the local profile, on the full application context (PostgreSQL Testcontainer). */
@SpringBootTest(properties = "app.attachments.root=${java.io.tmpdir}/pitscc-test-attachments")
@AutoConfigureMockMvc
@ActiveProfiles({"test", "local"})
class OpenApiIT {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    private final MockMvc mockMvc;

    @Autowired
    OpenApiIT(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void shouldServeTheOpenApiDescriptionAtApiDocs() throws Exception {
        mockMvc.perform(get("/api/docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").value(startsWith("3.")))
                .andExpect(jsonPath("$.info.title").value("Personal IT Support Command Center API"))
                .andExpect(jsonPath("$.info.version").value("v1"));
    }

    @Test
    void shouldServeTheSwaggerUiUnderApiDocs() throws Exception {
        mockMvc.perform(get("/api/docs/ui"))
                .andExpect(status().is3xxRedirection());
    }
}
