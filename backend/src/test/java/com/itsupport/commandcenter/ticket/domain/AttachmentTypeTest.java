package com.itsupport.commandcenter.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** TASK-022: the extension picks the type; the first bytes must then fit it. */
class AttachmentTypeTest {

    static final byte[] PDF = "%PDF-1.7\n%âãÏÓ\n".getBytes(StandardCharsets.ISO_8859_1);
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};
    static final byte[] ZIP = {'P', 'K', 3, 4, 20, 0};
    static final byte[] EXE = {'M', 'Z', (byte) 0x90, 0, 3, 0};

    @Test
    void shouldFindTheTypeByExtensionIgnoringCase() {
        assertThat(AttachmentType.byExtension("PDF")).contains(AttachmentType.PDF);
        assertThat(AttachmentType.byExtension("jpeg")).contains(AttachmentType.JPG);
        assertThat(AttachmentType.byExtension("Jpg")).contains(AttachmentType.JPG);
        assertThat(AttachmentType.byExtension("exe")).isEmpty();
        assertThat(AttachmentType.byExtension("html")).isEmpty();
        assertThat(AttachmentType.byExtension("svg")).isEmpty();
        assertThat(AttachmentType.byExtension(null)).isEmpty();
    }

    @Test
    void shouldMatchEachBinaryTypeOnlyByItsOwnSignature() {
        assertThat(AttachmentType.PDF.matches(PDF)).isTrue();
        assertThat(AttachmentType.PNG.matches(PNG)).isTrue();
        assertThat(AttachmentType.JPG.matches(JPEG)).isTrue();
        assertThat(AttachmentType.DOCX.matches(ZIP)).isTrue();
        assertThat(AttachmentType.XLSX.matches(ZIP)).isTrue();

        assertThat(AttachmentType.PDF.matches(PNG)).isFalse();
        assertThat(AttachmentType.PDF.matches(EXE)).isFalse();
        assertThat(AttachmentType.PNG.matches(JPEG)).isFalse();
        assertThat(AttachmentType.JPG.matches(PDF)).isFalse();
        assertThat(AttachmentType.DOCX.matches(PDF)).isFalse();
        assertThat(AttachmentType.ZIP.matches(new byte[] {'P', 'K', 5, 6})).isFalse();
        assertThat(AttachmentType.PDF.matches(new byte[] {'%', 'P'})).isFalse();
        assertThat(AttachmentType.PDF.matches(new byte[0])).isFalse();
    }

    @Test
    void shouldAcceptTextInAnyEightBitEncodingButNotBinaries() {
        byte[] utf8 = "id;nome\r\n1;Conceição\tok\f\n".getBytes(StandardCharsets.UTF_8);
        byte[] windows1252 = "2026-12-19 erro: ligação recusada\r\n".getBytes(java.nio.charset.Charset.forName("windows-1252"));

        assertThat(AttachmentType.CSV.matches(utf8)).isTrue();
        assertThat(AttachmentType.LOG.matches(windows1252)).isTrue();
        assertThat(AttachmentType.TXT.matches(EXE)).isFalse();
        assertThat(AttachmentType.TXT.matches(PNG)).isFalse();
        assertThat(AttachmentType.TXT.matches("utf16".getBytes(StandardCharsets.UTF_16LE))).isFalse();
        assertThat(AttachmentType.TXT.matches("esc\u001b[31m".getBytes(StandardCharsets.US_ASCII))).isFalse();
    }

    @Test
    void shouldServeTheCanonicalContentTypeAndKnowOfficeFolders() {
        assertThat(AttachmentType.PDF.contentType()).isEqualTo("application/pdf");
        assertThat(AttachmentType.LOG.contentType()).isEqualTo("text/plain");
        assertThat(AttachmentType.DOCX.requiredZipFolder()).contains("word/");
        assertThat(AttachmentType.XLSX.requiredZipFolder()).contains("xl/");
        assertThat(AttachmentType.ZIP.requiredZipFolder()).isEmpty();
    }
}
