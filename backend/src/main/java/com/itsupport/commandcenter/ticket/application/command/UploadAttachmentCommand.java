package com.itsupport.commandcenter.ticket.application.command;

import java.io.InputStream;
import java.util.Objects;
import java.util.UUID;

/**
 * Attach a file to a ticket.
 *
 * @param fileName the name the client gave the file, checked but never used as a path
 * @param declaredSize the size the client announced, for an early refusal; the stored size is
 *        counted while copying
 * @param content the bytes; the caller closes the stream
 */
public record UploadAttachmentCommand(UUID ticketId, String fileName, long declaredSize, InputStream content) {

    public UploadAttachmentCommand {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(content, "content");
    }
}
