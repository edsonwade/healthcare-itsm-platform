package com.itsupport.commandcenter.catalog.api.dto;

/** Validation shared by the tag requests. */
final class TagRequests {

    /** A design-token name such as {@code tag-blue}: lower case, digits and hyphens, at most 30. */
    static final String COLOR_TOKEN = "^[a-z][a-z0-9-]{0,29}$";
    static final String COLOR_TOKEN_MESSAGE = "must be a design token name such as tag-blue";

    private TagRequests() {
    }
}
