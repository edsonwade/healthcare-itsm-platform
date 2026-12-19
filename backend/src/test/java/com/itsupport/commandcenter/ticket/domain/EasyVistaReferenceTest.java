package com.itsupport.commandcenter.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import org.junit.jupiter.api.Test;

class EasyVistaReferenceTest {

    @Test
    void shouldStripSurroundingBlanks() {
        assertThat(new EasyVistaReference("  I-2026-0001 ").value()).isEqualTo("I-2026-0001");
        assertThat(new EasyVistaReference("x".repeat(50)).value()).hasSize(50);
    }

    @Test
    void shouldRefuseEmptyTooLongOrControlCharacters() {
        for (String bad : new String[] {null, "", "   ", "x".repeat(51), "I-1\nI-2", "I-\u00001"}) {
            assertThatThrownBy(() -> new EasyVistaReference(bad)).isInstanceOf(DomainRuleViolationException.class);
        }
    }
}
