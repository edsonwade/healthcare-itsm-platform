package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.identity.domain.RefreshTokenRepository;
import com.itsupport.commandcenter.identity.domain.RevokedAccessTokenRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removes token rows nobody can use any more (ADR-019): deny-list entries of access tokens that
 * have expired anyway, and refresh tokens past their absolute expiry. Runs on
 * {@code app.security.purge-cron} (hourly by default).
 */
@Service
public class TokenPurgeService {

    private static final Logger LOG = LoggerFactory.getLogger(TokenPurgeService.class);

    private final RefreshTokenRepository refreshTokens;
    private final RevokedAccessTokenRepository revokedAccessTokens;
    private final Clock clock;

    public TokenPurgeService(RefreshTokenRepository refreshTokens, RevokedAccessTokenRepository revokedAccessTokens,
            Clock clock) {
        this.refreshTokens = refreshTokens;
        this.revokedAccessTokens = revokedAccessTokens;
        this.clock = clock;
    }

    /** Counts of deleted rows. */
    public record PurgeResult(int revokedAccessTokens, int refreshTokens) {
    }

    @Scheduled(cron = "${app.security.purge-cron}", zone = "UTC")
    @Transactional
    public PurgeResult purgeExpired() {
        Instant now = clock.instant();
        int accessRows = revokedAccessTokens.deleteExpired(now);
        refreshTokens.unlinkExpired(now);
        int refreshRows = refreshTokens.deleteExpired(now);
        LOG.debug("Token purge removed {} deny-list entries and {} refresh tokens", accessRows, refreshRows);
        return new PurgeResult(accessRows, refreshRows);
    }
}
