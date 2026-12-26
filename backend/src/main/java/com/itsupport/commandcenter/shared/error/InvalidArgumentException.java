package com.itsupport.commandcenter.shared.error;

/** A caller passed a value the code cannot accept: a programming or configuration error. */
public class InvalidArgumentException extends IllegalArgumentException {

    public InvalidArgumentException(String code, Object... args) {
        super(Messages.get(code, args));
    }

    public InvalidArgumentException(Throwable cause, String code, Object... args) {
        super(Messages.get(code, args), cause);
    }
}
