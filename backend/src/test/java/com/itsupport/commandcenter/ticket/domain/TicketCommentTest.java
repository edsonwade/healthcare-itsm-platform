package com.itsupport.commandcenter.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketCommentTest {

    @Test
    void shouldStripTheBodyAndRefuseEmptyOrTooLongText() {
        TicketComment comment = new TicketComment(UUID.randomUUID(), UUID.randomUUID(), "  Called the user  ");
        assertThat(comment.getBody()).isEqualTo("Called the user");

        comment.edit("Called twice");
        assertThat(comment.getBody()).isEqualTo("Called twice");

        assertThatThrownBy(() -> comment.edit("   ")).isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> comment.edit("x".repeat(TicketComment.BODY_MAX + 1)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(comment.getBody()).isEqualTo("Called twice");
    }

    @Test
    void shouldNotTreatAnUnsavedCommentAsWrittenByAnyone() {
        TicketComment comment = new TicketComment(UUID.randomUUID(), UUID.randomUUID(), "text");

        assertThat(comment.isWrittenBy("someone")).isFalse();
        assertThat(comment.isWrittenBy(null)).isFalse();
    }
}
