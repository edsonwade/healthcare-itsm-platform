package com.itsupport.commandcenter.config;

import com.itsupport.commandcenter.identity.application.OwnerBootstrapProperties;
import com.itsupport.commandcenter.shared.error.NotSupportedException;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing (SECURITY_ARCHITECTURE.md §2, ADR-019): a {@link DelegatingPasswordEncoder}
 * that writes Argon2id ({@code {argon2}...}) and still verifies {@code {bcrypt}} hashes so they
 * can be upgraded on the next password change.
 *
 * <p>Argon2id parameters follow the OWASP Password Storage Cheat Sheet minimum
 * (m = 19 MiB, t = 2, p = 1) with a 16-byte salt and 32-byte hash.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OwnerBootstrapProperties.class)
public class PasswordEncoderConfig {

    /** Prefix id of the default encoder, stored at the start of every new hash. */
    public static final String DEFAULT_ENCODER_ID = "argon2";

    static final int SALT_LENGTH_BYTES = 16;
    static final int HASH_LENGTH_BYTES = 32;
    static final int PARALLELISM = 1;
    static final int MEMORY_KIB = 19 * 1024;
    static final int ITERATIONS = 2;

    @Bean
    public PasswordEncoder passwordEncoder() {
        Map<String, PasswordEncoder> encoders = Map.of(
                DEFAULT_ENCODER_ID,
                new Argon2PasswordEncoder(SALT_LENGTH_BYTES, HASH_LENGTH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS),
                "bcrypt", new BCryptPasswordEncoder());
        DelegatingPasswordEncoder delegating = new DelegatingPasswordEncoder(DEFAULT_ENCODER_ID, encoders);
        // A stored value without a known {id} prefix never matches (instead of throwing at sign-in).
        delegating.setDefaultPasswordEncoderForMatches(new RejectingPasswordEncoder());
        return delegating;
    }

    /** Matches nothing and encodes nothing: used only for hashes with an unknown or missing prefix. */
    private static final class RejectingPasswordEncoder implements PasswordEncoder {

        @Override
        public String encode(CharSequence rawPassword) {
            throw new NotSupportedException("encoder.encode.unsupported");
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            return false;
        }
    }
}
