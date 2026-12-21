package com.itsupport.commandcenter.investigation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InvestigationTest {

    private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    private static InvestigationText text(String title) {
        return new InvestigationText(title, " slow login ", "", "  ", "dns", "flushed cache");
    }

    private static Investigation open() {
        return Investigation.record(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, text("VPN drops"));
    }

    @Test
    void shouldRecordAnOpenInvestigationWithStrippedTextAndBlankFieldsAsNull() {
        Investigation investigation = open();

        assertThat(investigation.getStatus()).isEqualTo(InvestigationStatus.OPEN);
        assertThat(investigation.isOpen()).isTrue();
        assertThat(investigation.getTitle()).isEqualTo("VPN drops");
        assertThat(investigation.getSymptoms()).isEqualTo("slow login");
        assertThat(investigation.getNotes()).isNull();
        assertThat(investigation.getFindings()).isNull();
        assertThat(investigation.getRootCause()).isEqualTo("dns");
        assertThat(investigation.getActionsTaken()).isEqualTo("flushed cache");
        assertThat(investigation.getStartedAt()).isNull();
        assertThat(investigation.getCompletedAt()).isNull();
    }

    @Test
    void shouldRequireATitleAndLimitFieldLengths() {
        assertThatThrownBy(() -> Investigation.record(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                text("   "))).isInstanceOf(DomainRuleViolationException.class).hasMessageContaining("title");
        String tooLong = "x".repeat(Investigation.TEXT_MAX + 1);
        Investigation investigation = open();
        assertThatThrownBy(() -> investigation.describe(new InvestigationText("t", tooLong, null, null, null, null)))
                .isInstanceOf(DomainRuleViolationException.class).hasMessageContaining("symptoms");
        assertThatThrownBy(() -> investigation.describe(
                new InvestigationText("x".repeat(Investigation.TITLE_MAX + 1), null, null, null, null, null)))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void shouldKeepTheFirstWorkStart() {
        Investigation investigation = open();

        investigation.markWorkStarted(T0);
        investigation.markWorkStarted(T0.plusSeconds(600));

        assertThat(investigation.getStartedAt()).isEqualTo(T0);
    }

    @Test
    void shouldCompleteOnceAndThenRefuseChanges() {
        Investigation investigation = open();
        investigation.markWorkStarted(T0);

        investigation.complete(T0.plusSeconds(3600));

        assertThat(investigation.getStatus()).isEqualTo(InvestigationStatus.COMPLETED);
        assertThat(investigation.getCompletedAt()).isEqualTo(T0.plusSeconds(3600));
        assertThatThrownBy(() -> investigation.complete(T0.plusSeconds(7200))).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> investigation.describe(text("new"))).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> investigation.markWorkStarted(T0)).isInstanceOf(ConflictException.class);
    }

    @Test
    void shouldStartAndCompleteTogetherWhenNoSessionWasEverStarted() {
        Investigation investigation = open();

        investigation.complete(T0);

        assertThat(investigation.getStartedAt()).isEqualTo(T0);
        assertThat(investigation.getCompletedAt()).isEqualTo(T0);
    }

    @Test
    void shouldRejectACompletionBeforeTheStart() {
        Investigation investigation = open();
        investigation.markWorkStarted(T0);

        assertThatThrownBy(() -> investigation.complete(T0.minusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(investigation.isOpen()).isTrue();
    }
}
