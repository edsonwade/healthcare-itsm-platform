package com.itsupport.commandcenter.importexport.domain;

/** What to do with rows whose reference already has a ticket; always chosen by the user. */
public enum DuplicateStrategy {
    /** Leave the stored tickets as they are. */
    SKIP,
    /** Apply the changes and reopenings the preview shows. */
    UPDATE
}
