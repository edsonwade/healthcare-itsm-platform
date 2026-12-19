package com.itsupport.commandcenter.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** TASK-022: hostile file names are refused, not cleaned. */
class AttachmentFileNameTest {

    @Test
    void shouldKeepAnOrdinaryNameAndItsExtension() {
        AttachmentFileName name = new AttachmentFileName("  Relatório VPN (final) v2.PDF ");

        assertThat(name.value()).isEqualTo("Relatório VPN (final) v2.PDF");
        assertThat(name.extension()).isEqualTo("PDF");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "../../etc/passwd.pdf", "..\\..\\windows\\win.ini.txt", "a/b.pdf", "a\\b.pdf", "/abs.pdf",
        "C:evil.pdf", "C:\\temp\\x.pdf", "..", ".", "...pdf", "report..pdf", "x.pdf/..", "%2e%2e/x.pdf"
    })
    void shouldRefuseNamesThatCouldActAsPaths(String hostile) {
        assertThatThrownBy(() -> new AttachmentFileName(hostile)).isInstanceOf(DomainRuleViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "evil\u202Efdp.exe", "zero\u200Bwidth.pdf", "nul\u0000.pdf", "tab\tname.pdf", "line\nbreak.pdf",
        "del\u007F.pdf", "pipe|.pdf", "star*.pdf", "q?.pdf", "lt<.pdf", "quote\".pdf"
    })
    void shouldRefuseControlInvisibleAndForbiddenCharacters(String hostile) {
        assertThatThrownBy(() -> new AttachmentFileName(hostile)).isInstanceOf(DomainRuleViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "README", ".bashrc", ".pdf", "name."})
    void shouldRequireANameWithAnExtension(String name) {
        assertThatThrownBy(() -> new AttachmentFileName(name)).isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void shouldLimitTheLength() {
        String longest = "a".repeat(AttachmentFileName.MAX - 4) + ".pdf";

        assertThat(new AttachmentFileName(longest).value()).hasSize(AttachmentFileName.MAX);
        assertThatThrownBy(() -> new AttachmentFileName("a" + longest))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The file name must have at most 255 characters.");
    }
}
