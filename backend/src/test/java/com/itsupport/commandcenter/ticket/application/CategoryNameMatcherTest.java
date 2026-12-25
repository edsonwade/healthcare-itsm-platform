package com.itsupport.commandcenter.ticket.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.catalog.application.CategoryView;
import com.itsupport.commandcenter.ticket.application.CategoryNameMatcher.Match;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-045: matching a file's category text to the catalog. */
class CategoryNameMatcherTest {

    private final CategoryView printer = category("Impressão");
    private final CategoryView hardwareOther = category("Outros");
    private final CategoryView softwareOther = category("Outros");
    private final CategoryView hardware = category("Hardware", printer, hardwareOther);
    private final CategoryView software = category("Software", softwareOther);
    private final CategoryNameMatcher matcher = new CategoryNameMatcher(List.of(hardware, software));

    @Test
    void shouldMatchACategoryAUniqueSubcategoryOrAPathIgnoringCaseAndAccents() {
        assertThat(matcher.match("HARDWARE")).contains(new Match(hardware.id(), null, true));
        assertThat(matcher.match("impressao")).contains(new Match(hardware.id(), printer.id(), true));
        assertThat(matcher.match("Software / Outros")).contains(new Match(software.id(), softwareOther.id(), true));
        assertThat(matcher.match("Hardware > Impressão")).contains(new Match(hardware.id(), printer.id(), true));
    }

    @Test
    void shouldSayWhenOnlyTheFirstPartOrNothingMatches() {
        assertThat(matcher.match("Hardware/Scanner")).contains(new Match(hardware.id(), null, false));
        assertThat(matcher.match("Hardware/Impressão/Laser"))
                .contains(new Match(hardware.id(), printer.id(), false));
        // The name is used twice: not guessed.
        assertThat(matcher.match("Outros")).isEmpty();
        assertThat(matcher.match("Redes/VPN")).isEmpty();
        assertThat(matcher.match(null)).isEmpty();
    }

    private static CategoryView category(String name, CategoryView... subcategories) {
        return new CategoryView(UUID.randomUUID(), null, name, null, true, 0, 0, List.of(subcategories));
    }
}
