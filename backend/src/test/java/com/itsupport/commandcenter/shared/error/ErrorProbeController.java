package com.itsupport.commandcenter.shared.error;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Test-only controller that fails in every way the handler must map. */
@RestController
@RequestMapping("/test/errors")
class ErrorProbeController {

    /** Internal details the tests look for: none of it may reach a response. */
    static final String LEAKED_SQL = "SELECT internal_hash FROM app_users";
    static final String LEAKED_PATH = "C:\\srv\\attachments\\internal.pdf";

    record ProbeRequest(@NotBlank String subject, @Size(max = 10) String reference) {
    }

    @GetMapping("/not-found")
    void notFound() {
        throw NotFoundException.of("Ticket", "I261213_004817");
    }

    @GetMapping("/conflict")
    void conflict() {
        throw new ConflictException("EasyVista reference I261213_004817 is already registered.");
    }

    @GetMapping("/rule")
    void rule() {
        throw new DomainRuleViolationException("A resolution needs a summary.");
    }

    @GetMapping("/forbidden")
    void forbidden() {
        throw new ForbiddenOperationException("Only the owner can change SLA policies.");
    }

    /** What {@code @PreAuthorize} throws inside the handler call (Spring Security 6.3+). */
    @GetMapping("/access-denied")
    void accessDenied() {
        throw new AuthorizationDeniedException("Access Denied", new AuthorizationDecision(false));
    }

    @GetMapping("/optimistic")
    void optimistic() {
        throw new ObjectOptimisticLockingFailureException("Ticket", UUID.randomUUID());
    }

    @GetMapping("/integrity")
    void integrity() {
        throw new DataIntegrityViolationException(
                "ORA-00001: unique constraint (TEST.UK_TICKETS_EV_REF) violated; SQL [" + LEAKED_SQL + "]");
    }

    @GetMapping("/unexpected")
    void unexpected() {
        throw new IllegalStateException(LEAKED_SQL + " failed reading " + LEAKED_PATH);
    }

    @GetMapping("/constraint")
    void constraint() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            throw new ConstraintViolationException(validator.validate(new ProbeRequest(" ", "far too long reference")));
        }
    }

    @PostMapping("/validated")
    void validated(@Valid @RequestBody ProbeRequest request) {
    }

    @GetMapping("/typed/{id}")
    void typed(@PathVariable UUID id) {
    }

    @GetMapping("/param")
    void param(@RequestParam @Min(1) int size) {
    }
}
