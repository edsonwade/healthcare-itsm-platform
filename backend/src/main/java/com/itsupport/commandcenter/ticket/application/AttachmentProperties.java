package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.ticket.domain.AttachmentType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.attachments.*} (BACKEND_ARCHITECTURE.md §10, SECURITY_ARCHITECTURE.md §6).
 *
 * @param root folder that holds every attachment, outside any web root
 * @param maxSize largest accepted file (default 20 MB)
 * @param allowedTypes accepted {@link AttachmentType} names, case ignored; start-up fails on an
 *        unknown name
 */
@Validated
@ConfigurationProperties(prefix = "app.attachments")
public record AttachmentProperties(
        @NotNull Path root,
        @NotNull DataSize maxSize,
        @NotEmpty List<String> allowedTypes) {

    public AttachmentProperties {
        if (maxSize != null && maxSize.toBytes() <= 0) {
            throw new InvalidArgumentException("attachment.max-size.invalid");
        }
        if (allowedTypes != null) {
            allowedTypes = List.copyOf(allowedTypes);
            types(allowedTypes);
        }
    }

    public long maxBytes() {
        return maxSize.toBytes();
    }

    /** The accepted types. */
    public Set<AttachmentType> types() {
        return types(allowedTypes);
    }

    private static Set<AttachmentType> types(List<String> names) {
        Set<AttachmentType> types = EnumSet.noneOf(AttachmentType.class);
        for (String name : names) {
            try {
                types.add(AttachmentType.valueOf(name.strip().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException unknown) {
                String known = EnumSet.allOf(AttachmentType.class).stream()
                        .map(type -> type.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
                throw new InvalidArgumentException(unknown, "attachment.types.unknown", name, known);
            }
        }
        return types;
    }
}
