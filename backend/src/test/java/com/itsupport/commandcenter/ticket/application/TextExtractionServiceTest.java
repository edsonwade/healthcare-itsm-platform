package com.itsupport.commandcenter.ticket.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextExtractionServiceTest {

    private final TextExtractionService service = new TextExtractionService();

    @Test
    void shouldExtractFromPortugueseText() {
        String text = """
                Referência: I-230415
                Requerente: João Silva
                Aplicação: SAP Business One
                Erro: NullPointerException ao abrir o módulo de faturação
                Passos: 1. Abrir SAP 2. Clicar em Faturação 3. Aparece o erro
                """;
        TextExtractionResult result = service.extract(text);
        assertThat(result.easyVistaReference()).isEqualTo("I-230415");
        assertThat(result.requesterName()).isEqualTo("João Silva");
        assertThat(result.affectedApplication()).isEqualTo("SAP Business One");
        assertThat(result.errorMessage()).isEqualTo("NullPointerException ao abrir o módulo de faturação");
        assertThat(result.reportedSteps()).isEqualTo("1. Abrir SAP 2. Clicar em Faturação 3. Aparece o erro");
    }

    @Test
    void shouldExtractFromEnglishText() {
        String text = """
                Ticket: EV-98765
                Requester: Jane Doe
                Application: Microsoft Teams
                Error: Connection timeout after 30 seconds
                Steps: Open Teams, click on a channel, observe the timeout
                """;
        TextExtractionResult result = service.extract(text);
        assertThat(result.easyVistaReference()).isEqualTo("EV-98765");
        assertThat(result.requesterName()).isEqualTo("Jane Doe");
        assertThat(result.affectedApplication()).isEqualTo("Microsoft Teams");
        assertThat(result.errorMessage()).isEqualTo("Connection timeout after 30 seconds");
        assertThat(result.reportedSteps()).isEqualTo("Open Teams, click on a channel, observe the timeout");
    }

    @Test
    void shouldReturnNullsForBlankText() {
        TextExtractionResult result = service.extract("   ");
        assertThat(result.easyVistaReference()).isNull();
        assertThat(result.requesterName()).isNull();
        assertThat(result.affectedApplication()).isNull();
        assertThat(result.errorMessage()).isNull();
        assertThat(result.reportedSteps()).isNull();
    }

    @Test
    void shouldReturnNullsForNull() {
        TextExtractionResult result = service.extract(null);
        assertThat(result.easyVistaReference()).isNull();
        assertThat(result.requesterName()).isNull();
        assertThat(result.affectedApplication()).isNull();
        assertThat(result.errorMessage()).isNull();
        assertThat(result.reportedSteps()).isNull();
    }

    @Test
    void shouldExtractPartialMatches() {
        String text = "Referência: I-12345\nSome unstructured text without other fields";
        TextExtractionResult result = service.extract(text);
        assertThat(result.easyVistaReference()).isEqualTo("I-12345");
        assertThat(result.requesterName()).isNull();
        assertThat(result.affectedApplication()).isNull();
        assertThat(result.errorMessage()).isNull();
        assertThat(result.reportedSteps()).isNull();
    }

    @Test
    void shouldExtractReferenceWithHashSeparator() {
        String text = "Number: EV#001234";
        TextExtractionResult result = service.extract(text);
        assertThat(result.easyVistaReference()).isEqualTo("EV#001234");
    }

    @Test
    void shouldExtractWithEqualsSign() {
        String text = "Requerente= Maria Pereira\nSistema= Oracle EBS";
        TextExtractionResult result = service.extract(text);
        assertThat(result.requesterName()).isEqualTo("Maria Pereira");
        assertThat(result.affectedApplication()).isEqualTo("Oracle EBS");
    }
}
