package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.TagView;
import java.util.UUID;

public record TagResponse(UUID id, String name, String colorToken, long version) {

    public static TagResponse from(TagView view) {
        return new TagResponse(view.id(), view.name(), view.colorToken(), view.version());
    }
}
