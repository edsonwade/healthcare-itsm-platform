package com.itsupport.commandcenter.shared.error;

/** The application is in a state that does not allow the operation. */
public class InvalidStateException extends IllegalStateException {

    public InvalidStateException(String code, Object... args) {
        super(Messages.get(code, args));
    }

    public InvalidStateException(Throwable cause, String code, Object... args) {
        super(Messages.get(code, args), cause);
    }
}
