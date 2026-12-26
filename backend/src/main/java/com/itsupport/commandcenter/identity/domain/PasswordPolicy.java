package com.itsupport.commandcenter.identity.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Password rules (SECURITY_ARCHITECTURE.md §2): at least 12 characters, at most 128 (bounds the
 * Argon2 work an attacker can request), not blank, not a common password, and not containing
 * the username. Messages never repeat the password.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    public static final int MAX_LENGTH = 128;

    /**
     * Small built-in list of passwords that meet the length rule but appear in breach corpora,
     * compared case-insensitively. Not a substitute for length; it rejects the obvious ones.
     */
    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "123456789012", "1234567890123", "12345678901234", "123456123456", "111111111111",
            "000000000000", "123123123123", "qwertyuiop12", "qwertyuiop123", "qwerty123456",
            "1q2w3e4r5t6y", "1qaz2wsx3edc", "zaq12wsxcde3", "asdfghjkl123", "password1234",
            "password12345", "password123!", "passw0rd1234", "p@ssw0rd1234", "p@ssword1234",
            "iloveyou1234", "letmein12345", "welcome12345", "welcome123!!", "administrator",
            "administrator1", "admin1234567", "changeme1234", "changeme123!", "trustno11234",
            "football1234", "baseball1234", "superman1234", "sunshine1234", "princess1234",
            "monkey123456", "dragon123456", "master123456", "abc123456789", "abcdefghijkl",
            "aaaaaaaaaaaa", "passwordpassword", "qwertyqwerty", "starwars1234", "whatever1234",
            "computer1234", "internet1234", "helpdesk1234", "support12345", "servicedesk1");

    private PasswordPolicy() {
    }

    /** Rule violations for {@code rawPassword}; empty when the password is acceptable. */
    public static List<String> violations(String username, String rawPassword) {
        List<String> problems = new ArrayList<>();
        if (rawPassword == null || rawPassword.isBlank()) {
            problems.add(Messages.get("credential.blank"));
            return problems;
        }
        int length = rawPassword.codePointCount(0, rawPassword.length());
        if (length < MIN_LENGTH) {
            problems.add(Messages.get("credential.too-short", MIN_LENGTH));
        }
        if (length > MAX_LENGTH) {
            problems.add(Messages.get("credential.too-long", MAX_LENGTH));
        }
        String lower = rawPassword.toLowerCase(Locale.ROOT);
        if (COMMON_PASSWORDS.contains(lower)) {
            problems.add(Messages.get("credential.common"));
        }
        if (username != null && !username.isBlank()
                && lower.contains(username.strip().toLowerCase(Locale.ROOT))) {
            problems.add(Messages.get("credential.has-username"));
        }
        return problems;
    }

    /** Throws {@link DomainRuleViolationException} (HTTP 422) listing every broken rule. */
    public static void check(String username, String rawPassword) {
        List<String> problems = violations(username, rawPassword);
        if (!problems.isEmpty()) {
            throw new DomainRuleViolationException("credential.rejected", String.join(" ", problems));
        }
    }
}
