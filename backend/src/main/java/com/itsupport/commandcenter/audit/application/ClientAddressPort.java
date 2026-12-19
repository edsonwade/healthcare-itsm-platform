package com.itsupport.commandcenter.audit.application;

import java.util.Optional;

/**
 * Port: the network address of the client whose request is being handled, if any (scheduled jobs
 * and start-up have none). Implemented in {@code audit.infrastructure}; the application layer never
 * sees the servlet API.
 */
public interface ClientAddressPort {

    Optional<String> currentClientAddress();
}
