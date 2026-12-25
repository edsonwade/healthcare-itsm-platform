package com.itsupport.commandcenter.importexport.application.port;

/** Port: what the running transaction holds in memory. */
public interface UnitOfWork {

    /**
     * Writes the pending changes to the database, still uncommitted, and forgets the loaded entities.
     * Each write checks every loaded entity, so a long chunk gets slower with each row without this.
     * Entities read before must be read again.
     */
    void flushAndClear();
}
