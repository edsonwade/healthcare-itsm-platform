package com.itsupport.commandcenter.search.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.search.application.AnalysisChecklistView.CheckItem;
import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import com.itsupport.commandcenter.search.application.SimilarTicketView.Article;
import com.itsupport.commandcenter.search.application.SimilarTicketView.Match;
import com.itsupport.commandcenter.search.application.SimilarTicketView.PastResolution;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.TicketSourceView;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnalysisChecklistServiceTest {

    private static final UUID TICKET_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    private final TicketQueryService tickets = mock(TicketQueryService.class);
    private final SimilarTicketsQueryService similar = mock(SimilarTicketsQueryService.class);
    private final AnalysisChecklistService service = new AnalysisChecklistService(tickets, similar);

    @Test
    void shouldBuildSummaryFromTicketFields() {
        when(tickets.ticket(TICKET_ID)).thenReturn(ticket("Printer jam", "Paper stuck in tray 2", "Error 0x01", "HP LaserJet"));
        when(similar.similarTo(eq(TICKET_ID), any(int.class))).thenReturn(List.of());

        AnalysisChecklistView result = service.checklist(TICKET_ID);

        assertThat(result.problemSummary()).contains("Printer jam");
        assertThat(result.problemSummary()).contains("HP LaserJet");
        assertThat(result.problemSummary()).contains("Error 0x01");
    }

    @Test
    void shouldAddSelfChecksFromTicketData() {
        when(tickets.ticket(TICKET_ID)).thenReturn(ticket("VPN drops", "Connection lost", "Timeout 30s", "Cisco AnyConnect"));
        when(similar.similarTo(eq(TICKET_ID), any(int.class))).thenReturn(List.of());

        AnalysisChecklistView result = service.checklist(TICKET_ID);

        List<String> selfTexts = result.items().stream()
                .filter(i -> "SELF".equals(i.sourceType())).map(CheckItem::text).toList();
        assertThat(selfTexts).anyMatch(t -> t.contains("Timeout 30s"));
        assertThat(selfTexts).anyMatch(t -> t.contains("Cisco AnyConnect"));
        assertThat(selfTexts).anyMatch(t -> t.contains("Review the problem description"));
    }

    @Test
    void shouldSayNoSimilarTicketsWhenNoneFound() {
        when(tickets.ticket(TICKET_ID)).thenReturn(ticket("New issue", null, null, null));
        when(similar.similarTo(eq(TICKET_ID), any(int.class))).thenReturn(List.of());

        AnalysisChecklistView result = service.checklist(TICKET_ID);

        assertThat(result.items()).anyMatch(i -> i.text().contains("No similar resolved tickets"));
    }

    @Test
    void shouldAddChecksFromSimilarTickets() {
        when(tickets.ticket(TICKET_ID)).thenReturn(ticket("Printer error", null, "Error 0x01", null));
        UUID pastId = UUID.randomUUID();
        UUID articleId = UUID.randomUUID();
        SimilarTicketView past = new SimilarTicketView(
                new TicketSummary(pastId, "EV-100", "Old printer", "RESOLVED", "P3"),
                "Paper jam", "Error 0x01",
                new Match(List.of("printer"), null, List.of()),
                new PastResolution("Replaced fuser unit", "Fuser worn out", "Replace fuser", NOW, 3600L, null, "NOT_CONFIGURED"),
                List.of(new Article(articleId, "Printer maintenance guide", "PUBLISHED")));
        when(similar.similarTo(eq(TICKET_ID), any(int.class))).thenReturn(List.of(past));

        AnalysisChecklistView result = service.checklist(TICKET_ID);

        assertThat(result.items()).anyMatch(i -> "TICKET".equals(i.sourceType())
                && i.text().contains("root cause was: Fuser worn out") && i.sourceLabel().equals("EV-100"));
        assertThat(result.items()).anyMatch(i -> "TICKET".equals(i.sourceType())
                && i.text().contains("Replaced fuser unit"));
        assertThat(result.items()).anyMatch(i -> "ARTICLE".equals(i.sourceType())
                && i.text().contains("Printer maintenance guide") && i.sourceId().equals(articleId.toString()));
    }

    @Test
    void shouldNotAddNullRootCauseOrSummary() {
        when(tickets.ticket(TICKET_ID)).thenReturn(ticket("Test", null, null, null));
        UUID pastId = UUID.randomUUID();
        SimilarTicketView past = new SimilarTicketView(
                new TicketSummary(pastId, "EV-200", "Old test", "RESOLVED", "P5"),
                null, null,
                new Match(List.of("test"), null, List.of()),
                new PastResolution(null, null, null, NOW, 1800L, null, "NOT_CONFIGURED"),
                List.of());
        when(similar.similarTo(eq(TICKET_ID), any(int.class))).thenReturn(List.of(past));

        AnalysisChecklistView result = service.checklist(TICKET_ID);

        assertThat(result.items().stream().filter(i -> "TICKET".equals(i.sourceType()))).isEmpty();
    }

    @Test
    void shouldTruncateLongSummary() {
        String longError = "x".repeat(400);
        when(tickets.ticket(TICKET_ID)).thenReturn(ticket("Subject", "Long description", longError, null));
        when(similar.similarTo(eq(TICKET_ID), any(int.class))).thenReturn(List.of());

        AnalysisChecklistView result = service.checklist(TICKET_ID);

        assertThat(result.problemSummary().length()).isLessThanOrEqualTo(300);
        assertThat(result.problemSummary()).endsWith("…");
    }

    private static TicketView ticket(String subject, String description, String errorMessage, String affectedApp) {
        return new TicketView(TICKET_ID, "EV-999", subject, description, errorMessage, null, null, null, "P3",
                "OPEN", List.of(), null, NOW, null, null, null, null, null, List.of(), false, NOW, "test", NOW,
                "test", 1, new TicketSourceView(null, null, null, null, null, null), affectedApp, null);
    }
}
