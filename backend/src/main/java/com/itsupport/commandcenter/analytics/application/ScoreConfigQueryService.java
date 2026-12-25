package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The score weights in force and their history. */
@Service
@Transactional(readOnly = true)
public class ScoreConfigQueryService {

    private final PerformanceScoreConfigRepository configs;

    public ScoreConfigQueryService(PerformanceScoreConfigRepository configs) {
        this.configs = configs;
    }

    /** Empty until the owner publishes weights: none are assumed. */
    public Optional<ScoreConfigView> active() {
        return configs.findByActiveTrue().map(ScoreConfigView::of);
    }

    /** Every version, newest first. */
    public List<ScoreConfigView> versions() {
        return configs.findAllByOrderByConfigVersionDesc().stream().map(ScoreConfigView::of).toList();
    }
}
