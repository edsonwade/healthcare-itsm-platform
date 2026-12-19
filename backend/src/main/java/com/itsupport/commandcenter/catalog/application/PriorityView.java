package com.itsupport.commandcenter.catalog.application;

import java.util.UUID;

/** A fixed priority, as other modules and the API see it. */
public record PriorityView(UUID id, String code, String label, String levelName, String colorToken, int sortOrder) {
}
