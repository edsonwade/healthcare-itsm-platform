package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.PriorityView;
import java.util.UUID;

public record PriorityResponse(UUID id, String code, String label, String levelName, String colorToken,
        int sortOrder) {

    public static PriorityResponse from(PriorityView view) {
        return new PriorityResponse(view.id(), view.code(), view.label(), view.levelName(), view.colorToken(),
                view.sortOrder());
    }
}
