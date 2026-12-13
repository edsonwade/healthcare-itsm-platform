package com.itsupport.commandcenter.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Candidates are generated or built in code: no usable password literal in the test sources. */
class PasswordPolicyTest {

    private static final String USER = "owner";

    /** 43 random URL-safe characters: long, uncommon, never contains the username by design of the check. */
    private static String strongCandidate() {
        String candidate;
        do {
            candidate = TokenHashing.newRawToken();
        } while (candidate.toLowerCase().contains(USER));
        return candidate;
    }

    @Test
    void acceptsALongRandomCandidate() {
        String candidate = strongCandidate();
        assertThat(PasswordPolicy.violations(USER, candidate)).isEmpty();
        assertThatCode(() -> PasswordPolicy.check(USER, candidate)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\t\t\t\t\t\t\t\t\t\t\t"})
    void rejectsBlankCandidates(String candidate) {
        assertThat(PasswordPolicy.violations(USER, candidate)).containsExactly("Password must not be blank.");
    }

    @Test
    void enforcesTheTwelveCharacterMinimumCountingCodePoints() {
        String twelve = strongCandidate().substring(0, 12);
        assertThat(PasswordPolicy.violations(USER, twelve.substring(0, 11)))
                .contains("Password must have at least 12 characters.");
        assertThat(PasswordPolicy.violations(USER, twelve)).doesNotContain("Password must have at least 12 characters.");
        // 11 emoji are 22 UTF-16 chars but only 11 characters.
        assertThat(PasswordPolicy.violations(USER, "🔑".repeat(11)))
                .contains("Password must have at least 12 characters.");
    }

    @Test
    void capsTheLengthToBoundHashingWork() {
        String base = strongCandidate().substring(0, 32);
        assertThat(PasswordPolicy.violations(USER, base.repeat(4))).isEmpty();
        assertThat(PasswordPolicy.violations(USER, base.repeat(4) + "z"))
                .contains("Password must have at most 128 characters.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PASSWORD1234", "Qwertyuiop123", "123456789012", "ChangeMe123!"})
    void rejectsEntriesOfTheCommonListIgnoringCase(String candidate) {
        assertThat(PasswordPolicy.violations("someone", candidate)).contains("Password is too common.");
    }

    @Test
    void rejectsCandidatesContainingTheUsername() {
        String candidate = strongCandidate() + "Vanilson";
        assertThat(PasswordPolicy.violations("vanilson", candidate)).contains("Password must not contain the username.");
    }

    @Test
    void checkListsEveryBrokenRuleWithoutRepeatingTheCandidate() {
        String candidate = USER + "1";
        assertThatThrownBy(() -> PasswordPolicy.check(USER, candidate))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("at least 12 characters")
                .hasMessageContaining("must not contain the username")
                .hasMessageNotContaining(candidate);
    }
}
