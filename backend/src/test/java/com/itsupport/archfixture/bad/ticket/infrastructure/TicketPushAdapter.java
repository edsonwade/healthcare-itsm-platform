package com.itsupport.archfixture.bad.ticket.infrastructure;

import java.net.http.HttpClient;

/** Architecture fixture (ArchitectureRulesTest), violation: an outbound HTTP client type (field only, never used). */
public class TicketPushAdapter {

    HttpClient client;
}
