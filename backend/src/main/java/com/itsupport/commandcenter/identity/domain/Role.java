package com.itsupport.commandcenter.identity.domain;

/** Application roles (SECURITY_ARCHITECTURE.md §3); stored in {@code app_users.role_code}. */
public enum Role {
    /** Everything, including configuration, users and imports. */
    OWNER,
    /** Tickets, investigations, resolutions, knowledge, search, own analytics. */
    ANALYST,
    /** Read-only access to tickets, knowledge and dashboards. */
    VIEWER
}
