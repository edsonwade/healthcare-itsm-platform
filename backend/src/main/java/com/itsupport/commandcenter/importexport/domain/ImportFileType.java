package com.itsupport.commandcenter.importexport.domain;

import java.util.Locale;
import java.util.Optional;

/** The accepted import files, told apart by extension; each reader then checks the content. */
public enum ImportFileType {
    CSV, XLSX, JSON;

    public static Optional<ImportFileType> ofFileName(String fileName) {
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT);
        for (ImportFileType type : values()) {
            if (type.name().equals(extension)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
