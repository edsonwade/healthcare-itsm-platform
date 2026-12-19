package com.itsupport.commandcenter.identity.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Refresh tokens, looked up only by the hash of the presented value. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByFamilyId(UUID familyId);

    List<RefreshToken> findByAppUserIdAndRevokedAtIsNull(UUID appUserId);

    /**
     * First half of the purge: expired tokens stop pointing at their successor, so the rows can
     * be deleted in any order (self-referencing {@code replaced_by_id}, no cascade).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshToken t set t.replacedById = null where t.expiresAt <= :now and t.replacedById is not null")
    int unlinkExpired(@Param("now") Instant now);

    /** Second half of the purge: deletes tokens past their absolute expiry. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RefreshToken t where t.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
