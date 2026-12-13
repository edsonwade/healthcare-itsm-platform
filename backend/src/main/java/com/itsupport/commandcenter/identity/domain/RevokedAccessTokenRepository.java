package com.itsupport.commandcenter.identity.domain;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Deny-list of access-token IDs revoked before expiry. */
public interface RevokedAccessTokenRepository extends JpaRepository<RevokedAccessToken, String> {

    /** Removes entries whose token has expired anyway (purge job; the only delete path). */
    @Modifying
    @Query("delete from RevokedAccessToken r where r.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
