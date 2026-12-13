package com.itsupport.commandcenter.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Full start-up with the bootstrap variables set (values generated per run, as the environment
 * would provide them): the owner exists after start, with an Argon2id hash and a forced password change.
 */
@SpringBootTest
@ActiveProfiles("test")
class OwnerBootstrapIT {

    private static final String USERNAME = "owner-" + UUID.randomUUID().toString().substring(0, 8);
    private static final String INITIAL_SECRET = TokenHashing.newRawToken();

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
        registry.add("app.bootstrap.owner.username", () -> USERNAME);
        registry.add("app.bootstrap.owner.password", () -> INITIAL_SECRET);
        registry.add("app.bootstrap.owner.display-name", () -> "Bootstrap Owner");
    }

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final OwnerBootstrapService bootstrap;

    @Autowired
    OwnerBootstrapIT(AppUserRepository users, PasswordEncoder passwordEncoder, OwnerBootstrapService bootstrap) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.bootstrap = bootstrap;
    }

    @Test
    void ownerIsCreatedAtStartupWithArgon2idAndForcedPasswordChange() {
        AppUser owner = users.findByUsername(USERNAME).orElseThrow();
        assertThat(owner.getRole()).isEqualTo(Role.OWNER);
        assertThat(owner.getDisplayName()).isEqualTo("Bootstrap Owner");
        assertThat(owner.isPasswordChangeRequired()).isTrue();
        assertThat(owner.isEnabled()).isTrue();
        assertThat(owner.getTokenVersion()).isZero();
        assertThat(owner.getPasswordHash()).startsWith("{argon2}$argon2id$").doesNotContain(INITIAL_SECRET);
        assertThat(passwordEncoder.matches(INITIAL_SECRET, owner.getPasswordHash())).isTrue();
    }

    @Test
    void laterStartsNeverResetTheOwner() {
        String hashBefore = users.findByUsername(USERNAME).orElseThrow().getPasswordHash();

        assertThat(bootstrap.bootstrap()).isEqualTo(OwnerBootstrapService.Outcome.OWNER_EXISTS);
        assertThat(users.findByUsername(USERNAME).orElseThrow().getPasswordHash()).isEqualTo(hashBefore);
        assertThat(users.findAll().stream().filter(user -> user.getRole() == Role.OWNER)).hasSize(1);
    }
}
