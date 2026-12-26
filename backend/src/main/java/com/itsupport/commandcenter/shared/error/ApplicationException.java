package com.itsupport.commandcenter.shared.error;

import java.util.Objects;

/**
 * Root of the errors that application and domain code throw on purpose. The message is the
 * problem {@code detail} returned to the client, so it must be written for the user and never
 * contain SQL, file paths, secrets or personal data.
 *
 * <p>No HTTP types here: the domain throws these without depending on Spring Web; the status is
 * chosen by {@link GlobalExceptionHandler}.
 */
public abstract sealed class ApplicationException extends RuntimeException
        permits NotFoundException, ConflictException, DomainRuleViolationException, ForbiddenOperationException,
        InvalidRequestException {

    /** {@code code} is a key of {@code messages.properties}; {@code args} fill its placeholders. */
    protected ApplicationException(String code, Object... args) {
        super(Messages.get(Objects.requireNonNull(code, "code"), args));
    }
}
