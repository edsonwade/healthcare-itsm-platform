package com.itsupport.archfixture.bad.ticket.application;

import com.itsupport.archfixture.bad.config.FixtureSettings;
import com.itsupport.archfixture.bad.identity.application.AnalystDirectory;

/**
 * Architecture fixture (ArchitectureRulesTest), violations: a module depending on config, and the
 * ticket half of an identity/ticket cycle (ticket may use identity; identity may not use ticket).
 */
public class TicketQueryService {

    FixtureSettings settings;
    AnalystDirectory analysts;
}
