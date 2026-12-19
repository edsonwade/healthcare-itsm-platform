package com.itsupport.commandcenter.catalog.application;

import java.util.UUID;

public record TagView(UUID id, String name, String colorToken, long version) {
}
