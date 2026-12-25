package com.itsupport.commandcenter.importexport.domain;

/** The states {@code ck_import_jobs_status} allows; CONFIRMED and CANCELLED are not used yet. */
public enum ImportJobStatus {
    PREVIEWED, CONFIRMED, IMPORTING, COMPLETED, FAILED, CANCELLED
}
