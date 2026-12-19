package com.itsupport.commandcenter.ticket.application;

import java.io.InputStream;
import java.util.Objects;

/** An attachment to download: its metadata and its bytes. The caller closes {@code stream}. */
public record AttachmentContent(TicketAttachmentView attachment, InputStream stream) {

    public AttachmentContent {
        Objects.requireNonNull(attachment, "attachment");
        Objects.requireNonNull(stream, "stream");
    }
}
