package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.Messages;

/**
 * An uploaded file is larger than {@code app.attachments.max-size}. The web layer answers 413
 * (BACKEND_ARCHITECTURE.md §5).
 */
public class AttachmentTooLargeException extends RuntimeException {

    private final long maxBytes;

    public AttachmentTooLargeException(long maxBytes) {
        super(Messages.get("attachment.too-large", maxBytes));
        this.maxBytes = maxBytes;
    }

    public long maxBytes() {
        return maxBytes;
    }
}
