package com.itsupport.commandcenter.ticket.infrastructure;

import com.itsupport.commandcenter.ticket.application.port.ImageTextExtractionPort;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Reads text from an image with Tesseract via Tess4J (TASK-056). The image is decoded in memory
 * and never leaves the machine (AC-4). When Tesseract is not installed ({@code tessdata} absent),
 * every call returns an empty string.
 */
@Component
public class Tess4jImageTextExtractionAdapter implements ImageTextExtractionPort {

    private static final Logger log = LoggerFactory.getLogger(Tess4jImageTextExtractionAdapter.class);

    private final String dataPath;
    private final String language;
    private final boolean available;

    public Tess4jImageTextExtractionAdapter(
            @Value("${app.ocr.data-path:}") String dataPath,
            @Value("${app.ocr.language:eng+por}") String language) {
        this.dataPath = dataPath;
        this.language = language;
        this.available = checkAvailable(dataPath);
        if (!this.available) {
            log.info("Tesseract not available (data-path='{}'); photo text extraction disabled", dataPath);
        }
    }

    @Override
    public String extractText(InputStream image) {
        if (!available) {
            return "";
        }
        try {
            BufferedImage buffered = ImageIO.read(image);
            if (buffered == null) {
                return "";
            }
            Tesseract tesseract = new Tesseract();
            if (!dataPath.isEmpty()) {
                tesseract.setDatapath(dataPath);
            }
            tesseract.setLanguage(language);
            tesseract.setPageSegMode(6);
            String result = tesseract.doOCR(buffered);
            return result == null ? "" : result.strip();
        } catch (TesseractException | IOException e) {
            log.warn("OCR failed: {}", e.getMessage());
            return "";
        }
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    private static boolean checkAvailable(String dataPath) {
        if (dataPath.isEmpty()) {
            return false;
        }
        File tessdata = new File(dataPath);
        return tessdata.isDirectory();
    }
}
