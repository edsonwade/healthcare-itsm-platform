package com.itsupport.commandcenter.ticket.infrastructure;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.shared.error.StorageException;
import com.itsupport.commandcenter.ticket.application.AttachmentProperties;
import com.itsupport.commandcenter.ticket.application.AttachmentTooLargeException;
import com.itsupport.commandcenter.ticket.application.port.AttachmentStoragePort;
import com.itsupport.commandcenter.ticket.domain.AttachmentType;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Keeps attachment bytes on the local filesystem (ADR-012) at
 * {@code ${app.attachments.root}/{yyyy}/{mm}/{uuid}} (SECURITY_ARCHITECTURE.md §6).
 *
 * <p>Defences: keys must have exactly the generated shape; every resolved path must stay under
 * the root ({@code normalize().startsWith(root)}); a symbolic link anywhere between the root and
 * the file is refused; new files are created with {@code CREATE_NEW}, so nothing existing is ever
 * overwritten or followed; the size limit is enforced while copying, and a partial file is
 * removed.
 */
@Component
@EnableConfigurationProperties(AttachmentProperties.class)
public class FileSystemAttachmentStorageAdapter implements AttachmentStoragePort {

    private static final Logger LOG = LoggerFactory.getLogger(FileSystemAttachmentStorageAdapter.class);

    private static final Pattern KEY =
            Pattern.compile("\\d{4}/\\d{2}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final int BUFFER = 64 * 1024;

    private final Path root;

    public FileSystemAttachmentStorageAdapter(AttachmentProperties properties) {
        Path configured = properties.root().toAbsolutePath().normalize();
        try {
            Files.createDirectories(configured);
            this.root = configured.toRealPath();
        } catch (IOException e) {
            throw new StorageException(e, "attachment.root.unreadable");
        }
        if (!Files.isDirectory(root) || !Files.isWritable(root)) {
            throw new InvalidStateException("attachment.root.not-writable");
        }
    }

    @Override
    public StoredFile store(UUID id, YearMonth month, InputStream content, long maxBytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(content, "content");
        String key = "%04d/%02d/%s".formatted(month.getYear(), month.getMonthValue(), id);
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            requireNoLinks(target.getParent());
        } catch (IOException e) {
            throw new StorageException(e, "attachment.folder.failed");
        }
        OutputStream out;
        try {
            out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS);
        } catch (IOException e) {
            // Nothing was created (for example the file exists): there is nothing of ours to remove.
            throw new StorageException(e, "attachment.store.failed");
        }
        try {
            return copy(content, out, key, maxBytes);
        } catch (IOException | RuntimeException e) {
            removeQuietly(target);
            if (e instanceof IOException io) {
                throw new StorageException(io, "attachment.store.failed");
            }
            throw (RuntimeException) e;
        }
    }

    @Override
    public InputStream open(String storageKey) {
        Path file = resolve(storageKey);
        try {
            requireNoLinks(file);
            return Files.newInputStream(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
        } catch (IOException e) {
            throw new StorageException(e, "attachment.read.failed");
        }
    }

    @Override
    public List<String> zipEntryNames(String storageKey, int limit) {
        Path file = resolve(storageKey);
        requireNoLinks(file);
        List<String> names = new ArrayList<>();
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements() && names.size() < limit) {
                names.add(entries.nextElement().getName());
            }
            return names;
        } catch (IOException | IllegalArgumentException notAZip) {
            return List.of();
        }
    }

    @Override
    public void remove(String storageKey) {
        removeQuietly(resolve(storageKey));
    }

    /** Copies into {@code out}, which this method closes. */
    private StoredFile copy(InputStream content, OutputStream out, String key, long maxBytes) throws IOException {
        MessageDigest sha256 = sha256();
        byte[] head = new byte[AttachmentType.HEAD_BYTES];
        int headLength = 0;
        long size = 0;
        byte[] buffer = new byte[BUFFER];
        try (out) {
            int read;
            while ((read = content.read(buffer)) != -1) {
                size += read;
                if (size > maxBytes) {
                    throw new AttachmentTooLargeException(maxBytes);
                }
                if (headLength < head.length) {
                    int take = Math.min(read, head.length - headLength);
                    System.arraycopy(buffer, 0, head, headLength, take);
                    headLength += take;
                }
                sha256.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        return new StoredFile(key, size, HexFormat.of().formatHex(sha256.digest()), Arrays.copyOf(head, headLength));
    }

    /** The file of a key, which must have the generated shape and resolve under the root. */
    private Path resolve(String storageKey) {
        if (storageKey == null || !KEY.matcher(storageKey).matches()) {
            throw new InvalidArgumentException("attachment.storage.invalid");
        }
        Path file = root.resolve(storageKey).normalize();
        if (!file.startsWith(root) || file.equals(root)) {
            throw new InvalidArgumentException("attachment.storage.escapes");
        }
        return file;
    }

    /** Refuses a symbolic link at {@code path} or at any folder between the root and it. */
    private void requireNoLinks(Path path) {
        for (Path current = path; current != null && !current.equals(root); current = current.getParent()) {
            if (Files.isSymbolicLink(current)) {
                throw new InvalidStateException("attachment.storage.symlink");
            }
        }
    }

    private void removeQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOG.warn("Could not remove attachment file {} ({})", root.relativize(file), e.getClass().getSimpleName());
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new InvalidStateException(e, "attachment.digest.unavailable");
        }
    }
}
