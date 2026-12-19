package com.itsupport.commandcenter.ticket.application;

/**
 * An uploaded file is larger than {@code app.attachments.max-size}. The web layer answers 413
 * (BACKEND_ARCHITECTURE.md §5).
 */
public class AttachmentTooLargeException extends RuntimeException {

    private final long maxBytes;

    public AttachmentTooLargeException(long maxBytes) {
        super("The file is larger than the " + maxBytes + "-byte limit.");
        this.maxBytes = maxBytes;
    }

    public long maxBytes() {
        return maxBytes;
    }
}
