package com.itsupport.commandcenter.investigation.domain;

/** The Doc §3.5 text of an investigation; only the title is required. */
public record InvestigationText(String title, String symptoms, String notes, String findings, String rootCause,
        String actionsTaken) {
}
