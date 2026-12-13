package com.itsupport.archfixture.good.ticket.domain;

/**
 * Architecture fixture (ArchitectureRulesTest): a value object holding a reference typed by the
 * analyst. Allowed by the no-EasyVista rule, which only rejects connector code.
 */
public record EasyVistaReference(String value) {
}
