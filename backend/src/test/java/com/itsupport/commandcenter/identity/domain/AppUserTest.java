package com.itsupport.commandcenter.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AppUserTest {

    private static AppUser owner() {
        return AppUser.create(UUID.randomUUID(), "  Owner.Name ", "{argon2}hash", "Owner", Role.OWNER, "UTC", true);
    }

    @Test
    void newAccountIsEnabledUnlockedWithTokenVersionZero() {
        AppUser user = owner();
        assertThat(user.getUsername()).isEqualTo("owner.name");
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.isPasswordChangeRequired()).isTrue();
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getTokenVersion()).isZero();
    }

    @Test
    void changingThePasswordClearsTheForcedChangeAndRevokesTokens() {
        AppUser user = owner();
        user.changePasswordHash("{argon2}new");
        assertThat(user.getPasswordHash()).isEqualTo("{argon2}new");
        assertThat(user.isPasswordChangeRequired()).isFalse();
        assertThat(user.getTokenVersion()).isEqualTo(1);

        user.revokeAllTokens();
        assertThat(user.getTokenVersion()).isEqualTo(2);
    }

    @Test
    void requiresUsernameHashAndRole() {
        assertThatThrownBy(() -> AppUser.create(UUID.randomUUID(), " ", "h", "d", Role.VIEWER, "UTC", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AppUser.create(UUID.randomUUID(), "u", " ", "d", Role.VIEWER, "UTC", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AppUser.create(UUID.randomUUID(), "u", "h", "d", null, "UTC", false))
                .isInstanceOf(NullPointerException.class);
    }
}
