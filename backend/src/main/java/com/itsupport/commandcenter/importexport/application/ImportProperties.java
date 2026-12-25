package com.itsupport.commandcenter.importexport.application;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.import.*} (SECURITY_STANDARDS.md: size and row limits; DATABASE_ARCHITECTURE.md §7:
 * chunks of 500 rows).
 *
 * @param maxFileSize largest accepted file; must stay below {@code spring.servlet.multipart}'s limit
 * @param maxRows     most rows one file may have, titles not counted
 * @param chunkSize   rows imported per transaction
 */
@Validated
@ConfigurationProperties(prefix = "app.import")
public record ImportProperties(
        @NotNull @DefaultValue("10MB") DataSize maxFileSize,
        @Min(1) @DefaultValue("20000") int maxRows,
        @Min(1) @Max(1000) @DefaultValue("500") int chunkSize) {
}
