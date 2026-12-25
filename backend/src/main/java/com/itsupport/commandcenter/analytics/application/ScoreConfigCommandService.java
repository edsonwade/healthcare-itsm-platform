package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.command.PublishScoreConfigCommand;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.PriorityWeights;
import com.itsupport.commandcenter.analytics.domain.ScoreWeights;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Clock;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Score weights (owner only, SECURITY_ARCHITECTURE.md §5). Weights are never edited: publishing
 * creates the next version and retires the active one, so past snapshots keep theirs (ADR-016).
 */
@Service
@Transactional
@PreAuthorize("hasRole('OWNER')")
public class ScoreConfigCommandService {

    private final PerformanceScoreConfigRepository configs;
    private final UuidGenerator ids;
    private final Clock clock;

    public ScoreConfigCommandService(PerformanceScoreConfigRepository configs, UuidGenerator ids, Clock clock) {
        this.configs = configs;
        this.ids = ids;
        this.clock = clock;
    }

    public ScoreConfigView publish(PublishScoreConfigCommand command) {
        Objects.requireNonNull(command, "command");
        ScoreWeights weights = weights(command);
        int next = configs.findFirstByOrderByConfigVersionDesc()
                .map(latest -> latest.getConfigVersion() + 1).orElse(1);
        // Retire the active version first: the unique index allows one active version.
        configs.findByActiveTrue().ifPresent(PerformanceScoreConfig::deactivate);
        configs.flush();
        PerformanceScoreConfig created = PerformanceScoreConfig.create(ids.next(), next, weights, clock.instant());
        try {
            configs.saveAndFlush(created);
        } catch (DataIntegrityViolationException concurrent) {
            throw new ConflictException("Other score weights were published at the same time. Reload and try again.");
        }
        return ScoreConfigView.of(created);
    }

    private static ScoreWeights weights(PublishScoreConfigCommand command) {
        try {
            return new ScoreWeights(command.slaWeight(), command.resolutionWeight(), command.qualityWeight(),
                    command.effectivenessWeight(), command.workloadWeight(),
                    new PriorityWeights(command.p1Weight(), command.p2Weight(), command.p3Weight(),
                            command.p4Weight(), command.p5Weight()));
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new DomainRuleViolationException("Invalid score weights: " + invalid.getMessage());
        }
    }
}
