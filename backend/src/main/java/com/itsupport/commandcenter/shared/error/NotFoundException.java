package com.itsupport.commandcenter.shared.error;

/** A requested resource does not exist (HTTP 404). */
public non-sealed class NotFoundException extends ApplicationException {

    public NotFoundException(String detail) {
        super(detail);
    }

    /** {@code NotFoundException.of("Ticket", id)} gives "Ticket <id> was not found." */
    public static NotFoundException of(String resource, Object id) {
        return new NotFoundException(resource + " " + id + " was not found.");
    }
}
