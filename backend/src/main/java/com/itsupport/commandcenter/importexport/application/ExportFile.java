package com.itsupport.commandcenter.importexport.application;

/** A finished export. */
public record ExportFile(String name, String contentType, byte[] content) {
}
