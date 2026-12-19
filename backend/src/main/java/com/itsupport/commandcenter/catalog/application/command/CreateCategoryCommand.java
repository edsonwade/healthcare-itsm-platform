package com.itsupport.commandcenter.catalog.application.command;

import java.util.UUID;

/** {@code parentId} null creates a top-level category; otherwise a subcategory of that category. */
public record CreateCategoryCommand(UUID parentId, String name, String description, int sortOrder) {
}
