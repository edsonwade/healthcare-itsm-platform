package com.itsupport.commandcenter.ticket.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The file types an attachment may have (SECURITY_ARCHITECTURE.md §6), each with the extensions
 * that name it, the content type it is stored and served as, and the check of its first bytes.
 *
 * <p>The content type is the canonical one of the type, never the one the client declared. Which
 * types are accepted is configured ({@code app.attachments.allowed-types}); {@link #ZIP} is off by
 * default.
 */
public enum AttachmentType {

    PDF("application/pdf", Set.of("pdf"), Signature.PDF),
    PNG("image/png", Set.of("png"), Signature.PNG),
    JPG("image/jpeg", Set.of("jpg", "jpeg"), Signature.JPEG),
    TXT("text/plain", Set.of("txt"), Signature.TEXT),
    LOG("text/plain", Set.of("log"), Signature.TEXT),
    CSV("text/csv", Set.of("csv"), Signature.TEXT),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Set.of("xlsx"), Signature.ZIP),
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", Set.of("docx"), Signature.ZIP),
    ZIP("application/zip", Set.of("zip"), Signature.ZIP);

    /** How many leading bytes the content checks look at. */
    public static final int HEAD_BYTES = 8 * 1024;

    private final String contentType;
    private final Set<String> extensions;
    private final Signature signature;

    AttachmentType(String contentType, Set<String> extensions, Signature signature) {
        this.contentType = contentType;
        this.extensions = extensions;
        this.signature = signature;
    }

    /** The type named by the file name's extension (case ignored), if any. */
    public static Optional<AttachmentType> byExtension(String extension) {
        if (extension == null) {
            return Optional.empty();
        }
        String lower = extension.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(type -> type.extensions.contains(lower)).findFirst();
    }

    /** Whether the file's first bytes ({@code head}, at most {@link #HEAD_BYTES}) fit this type. */
    public boolean matches(byte[] head) {
        return head != null && head.length > 0 && signature.matches(head);
    }

    /**
     * For Office Open XML files: the folder every genuine file of this type has inside the ZIP
     * ({@code word/}, {@code xl/}); empty for other types.
     */
    public Optional<String> requiredZipFolder() {
        return switch (this) {
            case DOCX -> Optional.of("word/");
            case XLSX -> Optional.of("xl/");
            default -> Optional.empty();
        };
    }

    public String contentType() {
        return contentType;
    }

    public Set<String> extensions() {
        return extensions;
    }

    /** Leading-byte checks ("magic bytes"). */
    private enum Signature {
        PDF {
            @Override
            boolean matches(byte[] head) {
                return startsWith(head, 0x25, 0x50, 0x44, 0x46, 0x2D); // %PDF-
            }
        },
        PNG {
            @Override
            boolean matches(byte[] head) {
                return startsWith(head, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            }
        },
        JPEG {
            @Override
            boolean matches(byte[] head) {
                return startsWith(head, 0xFF, 0xD8, 0xFF);
            }
        },
        /** A local file header: an empty archive (PK 05 06) holds nothing worth attaching. */
        ZIP {
            @Override
            boolean matches(byte[] head) {
                return startsWith(head, 0x50, 0x4B, 0x03, 0x04);
            }
        },
        /**
         * Plain text in any 8-bit or UTF-8 encoding (Windows logs are often not UTF-8): no NUL and
         * no control character other than tab, line feed, form feed, carriage return and the
         * Ctrl-Z end-of-file marker. This keeps executables, images and UTF-16 out.
         */
        TEXT {
            @Override
            boolean matches(byte[] head) {
                for (byte value : head) {
                    int b = value & 0xFF;
                    boolean control = b < 0x20 && b != '\t' && b != '\n' && b != '\f' && b != '\r' && b != 0x1A;
                    if (control || b == 0x7F) {
                        return false;
                    }
                }
                return true;
            }
        };

        abstract boolean matches(byte[] head);

        static boolean startsWith(byte[] head, int... prefix) {
            if (head.length < prefix.length) {
                return false;
            }
            for (int i = 0; i < prefix.length; i++) {
                if ((head[i] & 0xFF) != prefix[i]) {
                    return false;
                }
            }
            return true;
        }
    }
}
