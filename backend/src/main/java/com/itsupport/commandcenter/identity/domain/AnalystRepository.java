package com.itsupport.commandcenter.identity.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Analyst registry. */
public interface AnalystRepository extends JpaRepository<Analyst, UUID> {

    Optional<Analyst> findByAppUserId(UUID appUserId);
}
