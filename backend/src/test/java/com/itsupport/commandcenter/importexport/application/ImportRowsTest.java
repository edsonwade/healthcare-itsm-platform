package com.itsupport.commandcenter.importexport.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.importexport.application.ImportRowEvaluator.Evaluated;
import com.itsupport.commandcenter.importexport.application.port.ImportFileReader.Row;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** TASK-045: finding the columns and checking a row, without a database. All data is invented. */
class ImportRowsTest {

    private static final Row TITLES = new Row(3, List.of("Assunto", "Grupo", "Nº do Incidente / Pedido",
            "Prioridade", "Data de Criação", "Informação Adicional"));

    private final ImportRowEvaluator evaluator = new ImportRowEvaluator(
            Clock.fixed(Instant.parse("2026-12-22T10:00:00Z"), ZoneOffset.UTC));

    // ---------------------------------------------------------------- the table

    @Test
    void shouldFindTheTitlesBelowAReportTitleAndIgnoreOtherColumns() {
        ImportTable table = ImportTable.of(List.of(new Row(1, List.of("Lista de pedidos")), TITLES,
                new Row(4, List.of(" VPN\n down\u0007 ", "x", "I1", "3", "1/12/2026", "one\ntwo")),
                new Row(6, List.of("Short row", "", "I2"))), 2);

        assertThat(table.records()).containsExactly(
                new ImportTable.Record(4, Map.of(ImportColumn.SUBJECT, "VPN  down", ImportColumn.REFERENCE, "I1",
                        ImportColumn.PRIORITY, "3", ImportColumn.RECEIVED_AT, "1/12/2026",
                        ImportColumn.ADDITIONAL_INFO, "one\ntwo")),
                new ImportTable.Record(6, Map.of(ImportColumn.SUBJECT, "Short row", ImportColumn.REFERENCE, "I2")));
    }

    @Test
    void shouldRefuseATableThatCannotBeImported() {
        Row data = new Row(4, List.of("a", "b", "c", "3", "1/12/2026", ""));
        refused(List.of(new Row(1, List.of("Assunto", "Prioridade")), data), "'Nº do Incidente / Pedido' was not found");
        refused(List.of(), "was not found");
        refused(List.of(TITLES), "no rows below");
        refused(List.of(TITLES, data, data, data), "more than 2 rows");
        refused(List.of(new Row(1, List.of("Nº do Pedido", "Assunto")), data),
                "Missing columns: 'Data de Criação', 'Prioridade'.");
        refused(List.of(new Row(1, List.of("Nº do Pedido", "Assunto", "ASSUNTO")), data), "'Assunto' appears twice");
    }

    private static void refused(List<Row> rows, String message) {
        assertThatThrownBy(() -> ImportTable.of(rows, 2)).isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining(message);
    }

    // ---------------------------------------------------------------- one row

    @Test
    void shouldReadAGoodRow() {
        Evaluated row = evaluate(Map.of(), "IN_PROGRESS");
        assertThat(row.problems()).isEmpty();
        assertThat(row.data().priorityCode()).isEqualTo("P3");
        assertThat(row.data().receivedAt()).isEqualTo("2026-12-01T09:30:00Z");
        assertThat(row.data().status()).isEqualTo("IN_PROGRESS");
        assertThat(evaluate(Map.of(ImportColumn.PRIORITY, "p1"), null).data().priorityCode()).isEqualTo("P1");
    }

    @Test
    void shouldReportEveryProblemOfARow() {
        assertThat(evaluate(Map.of(ImportColumn.PRIORITY, "9", ImportColumn.RECEIVED_AT, "31/02/2026",
                ImportColumn.SUBJECT, "", ImportColumn.STATUS, "Suspenso",
                ImportColumn.REQUESTER_EMAIL, "x".repeat(255)), null).problems()).containsExactly(
                        "The subject is required.",
                        "The priority must be one of P1, P2, P3, P4, P5.",
                        "The requester email must have at most 254 characters.",
                        "The creation date '31/02/2026' is not a date (day/month/year or ISO).",
                        "The status 'Suspenso' is not known: say what it stands for.");
        assertThat(evaluate(Map.of(ImportColumn.RECEIVED_AT, "23/12/2026"), null).problems())
                .containsExactly("The creation date is in the future: check the time zone.");
        assertThat(evaluate(Map.of(ImportColumn.RECEIVED_AT, "01/12/1899"), null).problems())
                .containsExactly("The creation date is before 1990.");
    }

    @Test
    void shouldKnowOnlyTheConfirmedStatuses() {
        assertThat(ImportRowEvaluator.knownStatus("ASSIGNADO")).contains("NEW");
        assertThat(ImportRowEvaluator.knownStatus("Em  progresso")).contains("IN_PROGRESS");
        assertThat(ImportRowEvaluator.knownStatus("Reaberto")).contains("REOPENED");
        assertThat(ImportRowEvaluator.knownStatus("Resolvido")).isEmpty();
        assertThat(ImportRowEvaluator.knownStatus(null)).isEmpty();
    }

    private Evaluated evaluate(Map<ImportColumn, String> changes, String status) {
        Map<ImportColumn, String> cells = new EnumMap<>(Map.of(ImportColumn.REFERENCE, "I1",
                ImportColumn.SUBJECT, "VPN", ImportColumn.PRIORITY, "3",
                ImportColumn.RECEIVED_AT, "01/12/2026 09:30"));
        cells.putAll(changes);
        return evaluator.evaluate(new ImportRowValues(cells, "Europe/Lisbon", status, List.of()));
    }
}
