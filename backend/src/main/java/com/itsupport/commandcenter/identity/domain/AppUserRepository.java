package com.itsupport.commandcenter.identity.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Login accounts. Usernames are looked up in their normalized form ({@link AppUser#normalizeUsername}). */
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String normalizedUsername);

    boolean existsByUsername(String normalizedUsername);

    boolean existsByRole(Role role);
}
