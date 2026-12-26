package com.itsupport.commandcenter.shared.error;

/**
 * The request conflicts with the current state (HTTP 409): duplicate EasyVista reference,
 * lifecycle transition no longer possible, concurrent change.
 */
public non-sealed class ConflictException extends ApplicationException {

    public ConflictException(String code, Object... args) {
        super(code, args);
    }
}
