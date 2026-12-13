package com.itsupport.commandcenter.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.identity.domain.TokenHashing;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordEncoderConfigTest {

    private final PasswordEncoder encoder = new PasswordEncoderConfig().passwordEncoder();

    // Generated per run: no password literal in the code base (security skill).
    private final String password = TokenHashing.newRawToken();

    @Test
    void encodesWithArgon2idByDefault() {
        String hash = encoder.encode(password);
        assertThat(hash).startsWith("{argon2}$argon2id$v=19$m=19456,t=2,p=1$");
        assertThat(hash).doesNotContain(password);
        assertThat(encoder.matches(password, hash)).isTrue();
        assertThat(encoder.matches(password + "x", hash)).isFalse();
        assertThat(encoder.upgradeEncoding(hash)).isFalse();
    }

    @Test
    void saltsEveryHash() {
        assertThat(encoder.encode(password)).isNotEqualTo(encoder.encode(password));
    }

    @Test
    void verifiesLegacyBcryptHashesAndAsksToUpgradeThem() {
        String legacy = "{bcrypt}" + new BCryptPasswordEncoder().encode(password);
        assertThat(encoder.matches(password, legacy)).isTrue();
        assertThat(encoder.upgradeEncoding(legacy)).isTrue();
    }

    @Test
    void rejectsHashesWithoutAKnownPrefix() {
        assertThat(encoder.matches(password, "plain-" + password)).isFalse();
    }
}
