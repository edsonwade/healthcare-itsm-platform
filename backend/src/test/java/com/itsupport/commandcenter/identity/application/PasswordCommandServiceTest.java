package com.itsupport.commandcenter.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.config.PasswordEncoderConfig;
import com.itsupport.commandcenter.identity.application.command.ChangePasswordCommand;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordCommandServiceTest {

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder encoder = new PasswordEncoderConfig().passwordEncoder();
    private final PasswordCommandService service = new PasswordCommandService(users, encoder);

    // Generated per run (security skill: no password literals).
    private final String current = TokenHashing.newRawToken();
    private final String next = TokenHashing.newRawToken();
    private AppUser user;

    @BeforeEach
    void storedUser() {
        user = AppUser.create(UUID.randomUUID(), "chief", encoder.encode(current), "Chief", Role.OWNER, "UTC", true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
    }

    @Test
    void storesANewArgon2HashClearsTheFlagAndRevokesTokens() {
        service.changePassword(new ChangePasswordCommand(user.getId(), current, next));

        assertThat(encoder.matches(next, user.getPasswordHash())).isTrue();
        assertThat(encoder.matches(current, user.getPasswordHash())).isFalse();
        assertThat(user.getPasswordHash()).startsWith("{argon2}");
        assertThat(user.isPasswordChangeRequired()).isFalse();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void rejectsAWrongCurrentPassword() {
        assertThatThrownBy(() -> service.changePassword(new ChangePasswordCommand(user.getId(), next, next)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("Current password is incorrect.");
        assertThat(user.isPasswordChangeRequired()).isTrue();
        assertThat(user.getTokenVersion()).isZero();
    }

    @Test
    void appliesThePolicyAndRefusesReuse() {
        assertThatThrownBy(() -> service.changePassword(
                        new ChangePasswordCommand(user.getId(), current, next.substring(0, 6))))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("at least 12 characters");
        assertThatThrownBy(() -> service.changePassword(new ChangePasswordCommand(user.getId(), current, current)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("New password must differ from the current password.");
        assertThat(user.isPasswordChangeRequired()).isTrue();
    }

    @Test
    void unknownUserIsNotFoundAndCommandNeverPrintsPasswords() {
        UUID missing = UUID.randomUUID();
        ChangePasswordCommand command = new ChangePasswordCommand(missing, current, next);
        assertThatThrownBy(() -> service.changePassword(command)).isInstanceOf(NotFoundException.class);
        assertThat(command.toString()).doesNotContain(current).doesNotContain(next);
    }
}
