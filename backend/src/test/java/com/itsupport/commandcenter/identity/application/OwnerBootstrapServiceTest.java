package com.itsupport.commandcenter.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.config.PasswordEncoderConfig;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class OwnerBootstrapServiceTest {

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder encoder = new PasswordEncoderConfig().passwordEncoder();
    private final UuidGenerator ids = new UuidGenerator(Clock.systemUTC());

    /** Generated per run (security skill: no password literals). */
    private final String initialSecret = TokenHashing.newRawToken();

    private OwnerBootstrapService service(OwnerBootstrapProperties properties) {
        return new OwnerBootstrapService(properties, users, encoder, ids);
    }

    @Test
    void createsTheOwnerWithAnArgon2HashAndForcedPasswordChange() {
        when(users.existsByRole(Role.OWNER)).thenReturn(false);
        when(users.existsByUsername("chief")).thenReturn(false);

        var outcome = service(new OwnerBootstrapProperties(" Chief ", initialSecret, null, "Europe/Lisbon")).bootstrap();

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users).save(saved.capture());
        AppUser owner = saved.getValue();
        assertThat(outcome).isEqualTo(OwnerBootstrapService.Outcome.CREATED);
        assertThat(owner.getUsername()).isEqualTo("chief");
        assertThat(owner.getDisplayName()).isEqualTo("chief");
        assertThat(owner.getRole()).isEqualTo(Role.OWNER);
        assertThat(owner.getTimeZone()).isEqualTo("Europe/Lisbon");
        assertThat(owner.isPasswordChangeRequired()).isTrue();
        assertThat(owner.getPasswordHash()).startsWith("{argon2}$argon2id$").doesNotContain(initialSecret);
        assertThat(encoder.matches(initialSecret, owner.getPasswordHash())).isTrue();
        assertThat(owner.getId().version()).isEqualTo(7);
    }

    @Test
    void neverTouchesAnExistingOwner() {
        when(users.existsByRole(Role.OWNER)).thenReturn(true);

        var outcome = service(new OwnerBootstrapProperties("chief", initialSecret, null, null)).bootstrap();

        assertThat(outcome).isEqualTo(OwnerBootstrapService.Outcome.OWNER_EXISTS);
        verify(users, never()).save(any());
    }

    @Test
    void createsNothingWithoutBothVariables() {
        when(users.existsByRole(Role.OWNER)).thenReturn(false);

        assertThat(service(new OwnerBootstrapProperties(null, null, null, null)).bootstrap())
                .isEqualTo(OwnerBootstrapService.Outcome.NOT_CONFIGURED);
        assertThat(service(new OwnerBootstrapProperties("chief", "", null, null)).bootstrap())
                .isEqualTo(OwnerBootstrapService.Outcome.NOT_CONFIGURED);
        assertThat(service(new OwnerBootstrapProperties(" ", initialSecret, null, null)).bootstrap())
                .isEqualTo(OwnerBootstrapService.Outcome.NOT_CONFIGURED);
        verify(users, never()).save(any());
    }

    @Test
    void stopsStartupWhenTheInitialPasswordBreaksThePolicyWithoutLeakingIt() {
        when(users.existsByRole(Role.OWNER)).thenReturn(false);
        String weak = initialSecret.substring(0, 8);

        assertThatThrownBy(() -> service(new OwnerBootstrapProperties("chief", weak, null, null)).bootstrap())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_BOOTSTRAP_OWNER_PASSWORD rejected")
                .hasMessageContaining("at least 12 characters")
                .hasMessageNotContaining(weak);
        verify(users, never()).save(any());
    }

    @Test
    void refusesAUsernameTakenByAnotherAccountAndAnInvalidZone() {
        when(users.existsByRole(Role.OWNER)).thenReturn(false);
        when(users.existsByUsername("analyst")).thenReturn(true);
        assertThatThrownBy(() -> service(new OwnerBootstrapProperties("analyst", initialSecret, null, null)).bootstrap())
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> service(new OwnerBootstrapProperties("chief", initialSecret, null, "Mars/Base")).bootstrap())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_BOOTSTRAP_OWNER_TIME_ZONE");
        verify(users, never()).save(any());
    }

    @Test
    void propertiesNeverPrintThePassword() {
        assertThat(new OwnerBootstrapProperties("chief", initialSecret, null, null).toString())
                .doesNotContain(initialSecret)
                .contains("<hidden>");
    }
}
