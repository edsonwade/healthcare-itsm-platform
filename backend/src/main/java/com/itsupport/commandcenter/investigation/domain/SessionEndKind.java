package com.itsupport.commandcenter.investigation.domain;

/**
 * How a working interval ended ({@code ticket_investigation_sessions.end_kind}): a pause expects the
 * work to resume in a new interval, a stop ends the work on the investigation for now.
 */
public enum SessionEndKind {
    PAUSED,
    STOPPED
}
