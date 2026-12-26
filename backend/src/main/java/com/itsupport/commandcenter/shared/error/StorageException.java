package com.itsupport.commandcenter.shared.error;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Reading or writing files failed. */
public class StorageException extends UncheckedIOException {

    public StorageException(IOException cause, String code, Object... args) {
        super(Messages.get(code, args), cause);
    }
}
