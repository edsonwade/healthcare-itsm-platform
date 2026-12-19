package com.itsupport.commandcenter.shared.error;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** MVC error mapping only; the security filter chain is covered by AuthApiIT (TASK-012). */
@WebMvcTest(ErrorProbeController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc;

    @Autowired
    GlobalExceptionHandlerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void shouldMapNotFoundTo404Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/not-found")), 404, "not-found")
                .andExpect(jsonPath("$.title").value("Not found"))
                .andExpect(jsonPath("$.detail").value("Ticket I261213_004817 was not found."))
                .andExpect(jsonPath("$.instance").value("/test/errors/not-found"));
    }

    @Test
    void shouldMapConflictTo409Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/conflict")), 409, "conflict")
                .andExpect(jsonPath("$.detail").value("EasyVista reference I261213_004817 is already registered."));
    }

    @Test
    void shouldMapBusinessRuleViolationTo422Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/rule")), 422, "business-rule-violation")
                .andExpect(jsonPath("$.title").value("Business rule violated"))
                .andExpect(jsonPath("$.detail").value("A resolution needs a summary."));
    }

    @Test
    void shouldMapForbiddenOperationTo403Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/forbidden")), 403, "forbidden");
    }

    @Test
    void shouldMapMethodSecurityRefusalTo403ProblemInsteadOf500() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/access-denied")), 403, "forbidden")
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.ACCESS_DENIED_DETAIL));
    }

    @Test
    void shouldMapOptimisticLockFailureTo409WithReloadAdvice() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/optimistic")), 409, "conflict")
                .andExpect(jsonPath("$.detail").value("The resource was changed by someone else. Reload it and try again."));
    }

    @Test
    void shouldMapDataIntegrityViolationTo409WithoutSql() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/integrity")), 409, "conflict")
                .andExpect(jsonPath("$.detail").value("The request conflicts with existing data."))
                .andExpect(content().string(not(containsString("ORA-"))))
                .andExpect(content().string(not(containsString("UK_TICKETS_EV_REF"))))
                .andExpect(content().string(not(containsString("internal_hash"))));
    }

    @Test
    void shouldMapUnexpectedErrorsTo500WithoutLeakingInternals() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/unexpected")), 500, "internal-error")
                .andExpect(jsonPath("$.title").value("Internal error"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.INTERNAL_DETAIL))
                .andExpect(content().string(not(containsString("internal_hash"))))
                .andExpect(content().string(not(containsString("internal.pdf"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("at com.itsupport"))));
    }

    @Test
    void shouldListInvalidFieldsOfARequestBody() throws Exception {
        expectProblem(mockMvc.perform(post("/test/errors/validated").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"\",\"reference\":\"far too long reference\"}")), 400, "bad-request")
                .andExpect(jsonPath("$.detail").value("The request has invalid fields."))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].field").value("reference"))
                .andExpect(jsonPath("$.errors[1].field").value("subject"))
                .andExpect(jsonPath("$.errors[1].message").isNotEmpty());
    }

    @Test
    void shouldListInvalidRequestParameters() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/param").param("size", "0")), 400, "bad-request")
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void shouldListConstraintViolationsFromServiceValidation() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/constraint")), 400, "bad-request")
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].field").value("reference"))
                .andExpect(jsonPath("$.errors[1].field").value("subject"));
    }

    @Test
    void shouldRejectMalformedJsonWith400() throws Exception {
        expectProblem(mockMvc.perform(post("/test/errors/validated").contentType(MediaType.APPLICATION_JSON)
                .content("{\"subject\":")), 400, "bad-request");
    }

    @Test
    void shouldRejectAPathVariableOfTheWrongTypeWith400() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/typed/not-a-uuid")), 400, "bad-request");
    }

    @Test
    void shouldRejectAMissingRequestParameterWith400() throws Exception {
        expectProblem(mockMvc.perform(get("/test/errors/param")), 400, "bad-request");
    }

    @Test
    void shouldReturn404ProblemForAnUnknownPath() throws Exception {
        expectProblem(mockMvc.perform(get("/test/nowhere")), 404, "not-found");
    }

    @Test
    void shouldReturn405ProblemForAnUnsupportedMethod() throws Exception {
        expectProblem(mockMvc.perform(post("/test/errors/not-found")), 405, "method-not-allowed");
    }

    @Test
    void shouldReturn415ProblemForAnUnsupportedContentType() throws Exception {
        expectProblem(mockMvc.perform(post("/test/errors/validated").contentType(MediaType.TEXT_PLAIN)
                .content("subject")), 415, "unsupported-media-type");
    }

    /** Checks the RFC 9457 shape every error shares and that no stack trace or exception leaks. */
    private static ResultActions expectProblem(ResultActions result, int status, String type) throws Exception {
        return result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.type").value(GlobalExceptionHandler.TYPE_PREFIX + type))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").isNotEmpty())
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.stackTrace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist())
                .andExpect(content().string(not(containsString("\tat "))));
    }
}
