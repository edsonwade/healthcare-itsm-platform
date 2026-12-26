package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;

/**
 * The ticket's reference in EasyVista, typed in by the user (no integration exists, ADR-007).
 * Unique across tickets ({@code uk_tickets_ev_ref}); surrounding blanks are removed.
 */
public record EasyVistaReference(String value) {

    public static final int MAX_LENGTH = 50;

    public EasyVistaReference {
        String stripped = value == null ? "" : value.strip();
        if (stripped.isEmpty()) {
            throw new DomainRuleViolationException("reference.required");
        }
        if (stripped.length() > MAX_LENGTH) {
            throw new DomainRuleViolationException("reference.length", MAX_LENGTH);
        }
        if (stripped.chars().anyMatch(Character::isISOControl)) {
            throw new DomainRuleViolationException("reference.characters");
        }
        value = stripped;
    }

    @Override
    public String toString() {
        return value;
    }
}
