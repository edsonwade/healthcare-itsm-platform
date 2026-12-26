package com.itsupport.commandcenter.shared.error;

/** The authenticated user may not perform this operation (HTTP 403). */
public non-sealed class ForbiddenOperationException extends ApplicationException {

    public ForbiddenOperationException(String code, Object... args) {
        super(code, args);
    }
}
