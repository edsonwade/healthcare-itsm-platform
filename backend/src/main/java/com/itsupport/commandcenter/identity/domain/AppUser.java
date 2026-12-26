package com.itsupport.commandcenter.identity.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * A login account ({@code app_users}). Holds only the password <em>hash</em> produced by the
 * application's {@code PasswordEncoder} (Argon2id, ADR-019); the raw password never reaches this class.
 *
 * <p>{@code tokenVersion} is copied into every access token (claim {@code tv}); incrementing it
 * invalidates all tokens of the user at once. State that security rules govern has no public setter.
 */
@Entity
@Table(name = "app_users")
public class AppUser extends AuditedEntity {

    @Column(name = "username", nullable = false, length = 100, updatable = false)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_code", nullable = false, length = 30)
    private Role role;

    @Column(name = "time_zone", nullable = false, length = 64)
    private String timeZone;

    @Column(name = "is_enabled", nullable = false)
    private boolean enabled;

    @Column(name = "is_pwd_change_req", nullable = false)
    private boolean passwordChangeRequired;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "token_version", nullable = false)
    private long tokenVersion;

    /** For JPA only. */
    protected AppUser() {
    }

    private AppUser(UUID id, String username, String passwordHash, String displayName, Role role, String timeZone,
            boolean passwordChangeRequired) {
        super(id);
        this.username = normalizeUsername(username);
        this.passwordHash = requireText(passwordHash, "passwordHash");
        this.displayName = requireText(displayName, "displayName").strip();
        this.role = Objects.requireNonNull(role, "role");
        this.timeZone = requireText(timeZone, "timeZone");
        this.enabled = true;
        this.passwordChangeRequired = passwordChangeRequired;
        this.failedLoginCount = 0;
        this.tokenVersion = 0;
    }

    /**
     * Creates an enabled account. {@code passwordChangeRequired} is true for accounts whose
     * password was set by someone else (the bootstrapped owner, accounts created by the owner).
     */
    public static AppUser create(UUID id, String username, String passwordHash, String displayName, Role role,
            String timeZone, boolean passwordChangeRequired) {
        return new AppUser(id, username, passwordHash, displayName, role, timeZone, passwordChangeRequired);
    }

    /** Usernames are case-insensitive: stored trimmed and lower-case. */
    public static String normalizeUsername(String username) {
        return requireText(username, "username").strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Replaces the password hash after the caller verified the current password and the policy.
     * Clears the forced-change flag and invalidates every token issued before (ADR-019).
     */
    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = requireText(newPasswordHash, "newPasswordHash");
        this.passwordChangeRequired = false;
        revokeAllTokens();
    }

    /** Invalidates every access token of this user (logout-all, disable, role change). */
    public void revokeAllTokens() {
        this.tokenVersion++;
    }

    /**
     * Replaces a hash made with an older encoder (BCrypt) by one made with the current default
     * (Argon2id) after a successful login. Unlike {@link #changePasswordHash} the password itself
     * is unchanged, so the forced-change flag and the token version stay as they are.
     */
    public void upgradePasswordHash(String rehashed) {
        this.passwordHash = requireText(rehashed, "rehashed");
    }

    /** True while a lockout is running at {@code now}. */
    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /** Can sign in or keep using tokens at {@code now}: enabled and not locked. */
    public boolean canAuthenticateAt(Instant now) {
        return enabled && !isLockedAt(now);
    }

    /**
     * Counts a failed sign-in (SECURITY_ARCHITECTURE.md §2). The {@code maxAttempts}-th consecutive
     * failure locks the account for {@code lockDuration}, resets the counter and invalidates every
     * token (ADR-019: lock increments the token version).
     *
     * @return true when this failure started a lockout
     */
    public boolean recordFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        Objects.requireNonNull(now, "now");
        if (maxAttempts < 1 || lockDuration == null || lockDuration.isNegative() || lockDuration.isZero()) {
            throw new InvalidArgumentException("lockout.policy.invalid");
        }
        if (lockedUntil != null && !isLockedAt(now)) {
            lockedUntil = null;
        }
        failedLoginCount++;
        if (failedLoginCount < maxAttempts) {
            return false;
        }
        failedLoginCount = 0;
        lockedUntil = now.plus(lockDuration);
        revokeAllTokens();
        return true;
    }

    /** A successful sign-in clears the failure counter and any expired lock. */
    public void recordSuccessfulLogin(Instant now) {
        this.failedLoginCount = 0;
        this.lockedUntil = null;
        this.lastLoginAt = Objects.requireNonNull(now, "now");
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new InvalidArgumentException("user.field.blank", name);
        }
        return value;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Role getRole() {
        return role;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isPasswordChangeRequired() {
        return passwordChangeRequired;
    }

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }
}
