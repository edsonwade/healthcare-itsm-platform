package com.itsupport.commandcenter.shared.error;

/** An operation this implementation deliberately does not offer. */
public class NotSupportedException extends UnsupportedOperationException {

    public NotSupportedException(String code, Object... args) {
        super(Messages.get(code, args));
    }
}
