package com.itsupport.commandcenter.analytics.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerformanceScoreConfigRepository extends JpaRepository<PerformanceScoreConfig, UUID> {

    Optional<PerformanceScoreConfig> findByActiveTrue();

    /** Every version, newest first. */
    List<PerformanceScoreConfig> findAllByOrderByConfigVersionDesc();

    Optional<PerformanceScoreConfig> findFirstByOrderByConfigVersionDesc();
}
