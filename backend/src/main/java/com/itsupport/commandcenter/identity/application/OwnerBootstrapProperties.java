package com.itsupport.commandcenter.identity.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * First-start owner account (SECURITY_ARCHITECTURE.md §2), bound only from the environment:
 * {@code APP_BOOTSTRAP_OWNER_USERNAME}, {@code APP_BOOTSTRAP_OWNER_PASSWORD} and optionally
 * {@code APP_BOOTSTRAP_OWNER_DISPLAY_NAME}, {@code APP_BOOTSTRAP_OWNER_TIME_ZONE}.
 * There is no default password anywhere: without both values no owner is created.
 *
 * @param username     login name of the owner
 * @param password     initial password; must pass {@code PasswordPolicy}; must be changed at first login
 * @param displayName  shown name; the username when absent
 * @param timeZone     IANA zone id; {@code UTC} when absent
 */
@ConfigurationProperties(prefix = "app.bootstrap.owner")
public record OwnerBootstrapProperties(String username, String password, String displayName, String timeZone) {

    /** True when both username and password are provided. */
    public boolean isConfigured() {
        return username != null && !username.isBlank() && password != null && !password.isEmpty();
    }

    /** Never prints the password (records include every component in toString by default). */
    @Override
    public String toString() {
        return "OwnerBootstrapProperties[username=" + username + ", password=" + (password == null ? "<unset>" : "<hidden>")
                + ", displayName=" + displayName + ", timeZone=" + timeZone + "]";
    }
}
