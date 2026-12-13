package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.PasswordPolicy;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.DateTimeException;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the owner account on first start from {@link OwnerBootstrapProperties}
 * (SECURITY_ARCHITECTURE.md §2). Runs once per start and is idempotent:
 * <ul>
 *   <li>an {@link Role#OWNER} already exists → nothing changes (the environment never resets a password);</li>
 *   <li>no owner and no configuration → a warning; nobody can log in until the variables are set;</li>
 *   <li>no owner and configuration → the owner is created with an Argon2id hash and must change the
 *       password at first login. A password that breaks the policy stops the start-up.</li>
 * </ul>
 * Nothing logged contains the password.
 */
@Service
public class OwnerBootstrapService implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(OwnerBootstrapService.class);
    private static final String DEFAULT_TIME_ZONE = "UTC";

    /** Result of one bootstrap run. */
    public enum Outcome { CREATED, OWNER_EXISTS, NOT_CONFIGURED }

    private final OwnerBootstrapProperties properties;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final UuidGenerator ids;

    public OwnerBootstrapService(OwnerBootstrapProperties properties, AppUserRepository users,
            PasswordEncoder passwordEncoder, UuidGenerator ids) {
        this.properties = properties;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.ids = ids;
    }

    // Transactional here too: run() calls bootstrap() on this instance, which bypasses the proxy.
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        bootstrap();
    }

    @Transactional
    public Outcome bootstrap() {
        if (users.existsByRole(Role.OWNER)) {
            LOG.debug("Owner account already exists; bootstrap skipped");
            return Outcome.OWNER_EXISTS;
        }
        if (!properties.isConfigured()) {
            LOG.warn("No owner account exists and APP_BOOTSTRAP_OWNER_USERNAME / APP_BOOTSTRAP_OWNER_PASSWORD "
                    + "are not set: nobody can sign in until they are provided");
            return Outcome.NOT_CONFIGURED;
        }
        String username = AppUser.normalizeUsername(properties.username());
        if (users.existsByUsername(username)) {
            throw new IllegalStateException(
                    "Owner bootstrap: the configured username already belongs to a non-owner account");
        }
        try {
            PasswordPolicy.check(username, properties.password());
        } catch (RuntimeException policyViolation) {
            // The message lists the broken rules only, never the password.
            throw new IllegalStateException("Owner bootstrap: APP_BOOTSTRAP_OWNER_PASSWORD rejected. "
                    + policyViolation.getMessage(), policyViolation);
        }
        AppUser owner = AppUser.create(ids.next(), username, passwordEncoder.encode(properties.password()),
                displayNameOr(username), Role.OWNER, timeZone(), true);
        users.save(owner);
        LOG.info("Owner account created from the environment; password change required at first sign-in");
        return Outcome.CREATED;
    }

    private String displayNameOr(String username) {
        String displayName = properties.displayName();
        return displayName == null || displayName.isBlank() ? username : displayName.strip();
    }

    private String timeZone() {
        String zone = properties.timeZone();
        if (zone == null || zone.isBlank()) {
            return DEFAULT_TIME_ZONE;
        }
        try {
            return ZoneId.of(zone.strip()).getId();
        } catch (DateTimeException invalid) {
            throw new IllegalStateException("Owner bootstrap: APP_BOOTSTRAP_OWNER_TIME_ZONE is not a valid zone id",
                    invalid);
        }
    }
}
