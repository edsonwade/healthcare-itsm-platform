package com.itsupport.commandcenter.shared.error;

/**
 * A well-formed request breaks a business rule (HTTP 422), for example a resolution without a
 * summary or SLA thresholds out of order (BACKEND_ARCHITECTURE.md §6).
 */
public non-sealed class DomainRuleViolationException extends ApplicationException {

    public DomainRuleViolationException(String code, Object... args) {
        super(code, args);
    }
}
