package com.itsupport.commandcenter.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TokenHashingTest {

    @Test
    void sha256MatchesTheStandardTestVector() {
        // FIPS 180-2 example "abc".
        assertThat(TokenHashing.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void rawTokensCarry256RandomBitsAndDoNotRepeat() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String raw = TokenHashing.newRawToken();
            assertThat(Base64.getUrlDecoder().decode(raw)).hasSize(32);
            assertThat(raw).doesNotContain("=", "+", "/");
            assertThat(seen.add(raw)).isTrue();
        }
    }

    @Test
    void storedFormIsLowerCaseHexAndNeverTheRawToken() {
        String raw = TokenHashing.newRawToken();
        String hash = TokenHashing.sha256Hex(raw);
        assertThat(TokenHashing.isSha256Hex(hash)).isTrue();
        assertThat(hash).isNotEqualTo(raw);
        assertThat(TokenHashing.isSha256Hex(raw)).isFalse();
        assertThat(TokenHashing.isSha256Hex(hash.toUpperCase())).isFalse();
        assertThat(TokenHashing.isSha256Hex(null)).isFalse();
    }

    @Test
    void rejectsEmptyInput() {
        assertThatThrownBy(() -> TokenHashing.sha256Hex("")).isInstanceOf(IllegalArgumentException.class);
    }
}
