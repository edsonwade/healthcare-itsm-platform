package com.itsupport.commandcenter.ticket.application.port;

import java.io.InputStream;

/**
 * Reads text from an image locally (TASK-056, AC-4: photos never leave the machine). The
 * implementation may use Tess4J/Tesseract or any other local engine. When Tesseract is not
 * installed, the fallback returns an empty string.
 */
public interface ImageTextExtractionPort {

    /** Reads text from the image; returns empty when nothing is detected or the engine is absent. */
    String extractText(InputStream image);

    /** Whether the OCR engine is available on this machine. */
    boolean isAvailable();
}
