package com.itsupport.commandcenter.identity.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Opaque refresh-token values (ADR-019): 256 random bits, URL-safe Base64 for the cookie, and
 * the lower-case hex SHA-256 that is the only form ever stored ({@code auth_refresh_tokens.token_hash}).
 *
 * <p>A plain SHA-256 is enough here (unlike passwords): the input already has 256 bits of entropy,
 * so it cannot be brute-forced, and the lookup must be deterministic.
 */
public final class TokenHashing {

    /** Random bytes per refresh token: 256 bits. */
    public static final int TOKEN_BYTES = 32;

    private static final Pattern SHA256_HEX = Pattern.compile("^[0-9a-f]{64}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private TokenHashing() {
    }

    /** A new raw token for the client. Never persist or log it. */
    public static String newRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Lower-case hex SHA-256 of the raw token, the form stored and looked up. */
    public static String sha256Hex(String rawToken) {
        Objects.requireNonNull(rawToken, "rawToken");
        if (rawToken.isEmpty()) {
            throw new InvalidArgumentException("hashing.input.empty");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new InvalidStateException(impossible, "hashing.unavailable");
        }
    }

    /** True when {@code value} has the stored hash format (64 lower-case hex characters). */
    public static boolean isSha256Hex(String value) {
        return value != null && SHA256_HEX.matcher(value).matches();
    }
}
