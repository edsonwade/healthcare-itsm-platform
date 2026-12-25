package com.itsupport.commandcenter.importexport.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** TASK-045: column titles, file types and dates of an import file. */
class ImportColumnTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    @Test
    void shouldRecogniseEachOfTheThirteenTitles() {
        assertThat(ImportColumn.values()).hasSize(13)
                .allSatisfy(column -> assertThat(ImportColumn.of(column.title())).contains(column));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "N° DO INCIDENTE/PEDIDO | REFERENCE",
            "numero do incidente / pedido | REFERENCE",
            "data de criacao | RECEIVED_AT",
            "  Estado   do  Atraso | DELAY_STATE",
            "E-mail do requerente | REQUESTER_EMAIL",
            "Nº Release | RELEASE_NUMBER",
            "tecnico_de_suporte | SUPPORT_TECHNICIAN"})
    void shouldIgnoreCaseAccentsAndPunctuationOfTitles(String title, ImportColumn column) {
        assertThat(ImportColumn.of(title)).contains(column);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Estados", "Grupo", "Requerente 2"})
    void shouldNotGuessOtherTitles(String title) {
        assertThat(ImportColumn.of(title)).isEmpty();
        assertThat(ImportColumn.of(null)).isEmpty();
    }

    @Test
    void shouldTellTheFileTypeFromTheExtension() {
        assertThat(ImportFileType.ofFileName("list.CSV")).contains(ImportFileType.CSV);
        assertThat(ImportFileType.ofFileName("a.b.xlsx")).contains(ImportFileType.XLSX);
        assertThat(ImportFileType.ofFileName("list.json")).contains(ImportFileType.JSON);
        assertThat(ImportFileType.ofFileName("list.xls")).isEmpty();
        assertThat(ImportFileType.ofFileName("list.pdf")).isEmpty();
        assertThat(ImportFileType.ofFileName("noextension")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            // Summer time in Lisbon is UTC+1, winter time is UTC.
            "03/07/2026 14:05, 2026-07-03T13:05:00Z",
            "3/7/2026 9:05:30, 2026-07-03T08:05:30Z",
            "03-12-2026 14:05, 2026-12-03T14:05:00Z",
            "03.12.2026, 2026-12-03T00:00:00Z",
            "2026-12-03, 2026-12-03T00:00:00Z",
            "2026-12-03T14:05, 2026-12-03T14:05:00Z",
            "2026-12-03 14:05:01.250, 2026-12-03T14:05:01.250Z",
            "2026-12-03T14:05:00+02:00, 2026-12-03T12:05:00Z",
            "2026-12-03T14:05:00Z, 2026-12-03T14:05:00Z"})
    void shouldReadDatesDayFirstInTheZoneOfTheFile(String text, Instant expected) {
        assertThat(ImportDates.parse(text, LISBON)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"31/02/2026", "12/25/2026", "yesterday", "46000", "2026", "03/07/26"})
    void shouldRefuseWhatIsNotADate(String text) {
        assertThat(ImportDates.parse(text, LISBON)).isEmpty();
    }
}
