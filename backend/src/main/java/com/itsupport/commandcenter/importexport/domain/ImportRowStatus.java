package com.itsupport.commandcenter.importexport.domain;

/** VALID and INVALID come from the preview; the others from the confirmed import. */
public enum ImportRowStatus {
    VALID, INVALID, IMPORTED, SKIPPED, FAILED
}
