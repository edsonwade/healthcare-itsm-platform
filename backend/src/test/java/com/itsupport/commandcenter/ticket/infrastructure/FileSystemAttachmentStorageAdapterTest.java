package com.itsupport.commandcenter.ticket.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.itsupport.commandcenter.ticket.application.AttachmentProperties;
import com.itsupport.commandcenter.ticket.application.AttachmentTooLargeException;
import com.itsupport.commandcenter.ticket.application.port.AttachmentStoragePort.StoredFile;
import com.itsupport.commandcenter.ticket.domain.AttachmentType;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.unit.DataSize;

/** TASK-022: generated keys, path containment, size limit while copying, checksum, no links. */
class FileSystemAttachmentStorageAdapterTest {

    private static final YearMonth MONTH = YearMonth.of(2026, 12);

    @TempDir
    Path temp;

    private Path root;
    private FileSystemAttachmentStorageAdapter storage;

    @BeforeEach
    void createStorage() throws IOException {
        root = temp.resolve("attachments");
        storage = new FileSystemAttachmentStorageAdapter(
                new AttachmentProperties(root, DataSize.ofMegabytes(20), List.of("pdf")));
        root = root.toRealPath();
    }

    @Test
    void shouldCreateTheRootAndStoreUnderAGeneratedKeyWithSizeAndSha256() throws Exception {
        UUID id = UUID.fromString("0190f5c2-1d2e-7a3b-8c4d-5e6f7a8b9c0d");
        byte[] content = bytes(100_000);

        StoredFile stored = storage.store(id, MONTH, new ByteArrayInputStream(content), 200_000);

        assertThat(stored.storageKey()).isEqualTo("2026/12/" + id);
        assertThat(stored.sizeBytes()).isEqualTo(content.length);
        assertThat(stored.sha256Checksum()).isEqualTo(sha256(content));
        assertThat(stored.head()).hasSize(AttachmentType.HEAD_BYTES)
                .containsExactly(java.util.Arrays.copyOf(content, AttachmentType.HEAD_BYTES));
        assertThat(Files.readAllBytes(root.resolve("2026").resolve("12").resolve(id.toString()))).isEqualTo(content);
        try (InputStream in = storage.open(stored.storageKey())) {
            assertThat(in.readAllBytes()).isEqualTo(content);
        }
    }

    @Test
    void shouldKeepAShortHeadForSmallFilesAndAcceptExactlyTheLimit() {
        StoredFile stored = storage.store(UUID.randomUUID(), MONTH, new ByteArrayInputStream(bytes(10)), 10);

        assertThat(stored.sizeBytes()).isEqualTo(10);
        assertThat(stored.head()).hasSize(10);
    }

    @Test
    void shouldStopAboveTheLimitAndKeepNothing() throws IOException {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> storage.store(id, MONTH, new ByteArrayInputStream(bytes(300_000)), 100_000))
                .isInstanceOf(AttachmentTooLargeException.class)
                .extracting(e -> ((AttachmentTooLargeException) e).maxBytes()).isEqualTo(100_000L);
        assertThat(files()).isEmpty();
    }

    @Test
    void shouldNeverOverwriteAnExistingFile() {
        UUID id = UUID.randomUUID();
        storage.store(id, MONTH, new ByteArrayInputStream(bytes(5)), 100);

        assertThatThrownBy(() -> storage.store(id, MONTH, new ByteArrayInputStream(bytes(7)), 100))
                .isInstanceOf(java.io.UncheckedIOException.class);
        try (InputStream in = storage.open("2026/12/" + id)) {
            assertThat(in.readAllBytes()).hasSize(5);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "../outside", "2026/12/../../../outside", "2026/12/0190f5c2-1d2e-7a3b-8c4d-5e6f7a8b9c0d/../../x",
        "/etc/passwd", "C:/Windows/win.ini", "2026\\12\\0190f5c2-1d2e-7a3b-8c4d-5e6f7a8b9c0d", "",
        "2026/12/report.pdf", "2026/12/0190F5C2-1D2E-7A3B-8C4D-5E6F7A8B9C0D"
    })
    void shouldRefuseAnyKeyThatIsNotAGeneratedOne(String key) {
        assertThatThrownBy(() -> storage.open(key)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.zipEntryNames(key, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.remove(key)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRefuseASymbolicLinkedFolderUnderTheRoot() throws IOException {
        Path outside = Files.createDirectories(temp.resolve("outside"));
        Files.createDirectories(root.resolve("2026"));
        try {
            Files.createSymbolicLink(root.resolve("2026").resolve("11"), outside);
        } catch (IOException | UnsupportedOperationException noLinkPrivilege) {
            assumeTrue(false, "this machine cannot create symbolic links");
        }

        assertThatThrownBy(() -> storage.store(UUID.randomUUID(), YearMonth.of(2026, 11),
                new ByteArrayInputStream(bytes(5)), 100))
                .isInstanceOf(IllegalStateException.class);
        try (Stream<Path> leaked = Files.list(outside)) {
            assertThat(leaked).isEmpty();
        }
    }

    @Test
    void shouldListZipEntriesOrNothingForANonZip() throws IOException {
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(zip)) {
            for (String name : List.of("[Content_Types].xml", "word/document.xml", "docProps/app.xml")) {
                out.putNextEntry(new ZipEntry(name));
                out.write("<x/>".getBytes());
                out.closeEntry();
            }
        }
        StoredFile docx = storage.store(UUID.randomUUID(), MONTH, new ByteArrayInputStream(zip.toByteArray()), 10_000);
        StoredFile text = storage.store(UUID.randomUUID(), MONTH, new ByteArrayInputStream(bytes(50)), 10_000);

        assertThat(storage.zipEntryNames(docx.storageKey(), 10))
                .containsExactly("[Content_Types].xml", "word/document.xml", "docProps/app.xml");
        assertThat(storage.zipEntryNames(docx.storageKey(), 2)).hasSize(2);
        assertThat(storage.zipEntryNames(text.storageKey(), 10)).isEmpty();
    }

    @Test
    void shouldRemoveAStoredFile() throws IOException {
        StoredFile stored = storage.store(UUID.randomUUID(), MONTH, new ByteArrayInputStream(bytes(5)), 100);

        storage.remove(stored.storageKey());
        storage.remove(stored.storageKey());

        assertThat(files()).isEmpty();
    }

    @Test
    void shouldRefuseAnUnknownAllowedType() {
        assertThatThrownBy(() -> new AttachmentProperties(root, DataSize.ofMegabytes(1), List.of("pdf", "exe")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknown type 'exe'");
        assertThat(new AttachmentProperties(root, DataSize.ofMegabytes(1), List.of(" PDF", "jpg")).types())
                .containsExactlyInAnyOrder(AttachmentType.PDF, AttachmentType.JPG);
    }

    private List<Path> files() throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    private static byte[] bytes(int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            bytes[i] = (byte) (i * 31 + 7);
        }
        return bytes;
    }

    private static String sha256(byte[] content) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    }
}
