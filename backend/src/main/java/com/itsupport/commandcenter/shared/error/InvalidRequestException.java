package com.itsupport.commandcenter.shared.error;

/** The request itself cannot be served (HTTP 400), for example an unsupported sort field. */
public non-sealed class InvalidRequestException extends ApplicationException {

    public InvalidRequestException(String code, Object... args) {
        super(code, args);
    }
}
