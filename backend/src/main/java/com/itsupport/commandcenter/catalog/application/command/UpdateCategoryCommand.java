package com.itsupport.commandcenter.catalog.application.command;

import java.util.UUID;

/** {@code expectedVersion} is the version the caller read; a different stored version is a conflict. */
public record UpdateCategoryCommand(UUID id, String name, String description, int sortOrder, boolean active,
        long expectedVersion) {
}
