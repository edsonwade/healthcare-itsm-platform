package com.itsupport.commandcenter.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TagTest {

    @Test
    void shouldCreateAndUpdateWithTrimmedValues() {
        Tag tag = Tag.create(UUID.randomUUID(), " VPN ", " tag-blue ");

        assertThat(tag.getName()).isEqualTo("VPN");
        assertThat(tag.getColorToken()).isEqualTo("tag-blue");

        tag.update("Remote", "");

        assertThat(tag.getName()).isEqualTo("Remote");
        assertThat(tag.getColorToken()).isNull();
    }

    @Test
    void shouldRejectInvalidValues() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> Tag.create(id, " ", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Tag.create(id, "x".repeat(51), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Tag.create(id, "Ok", "c".repeat(31))).isInstanceOf(IllegalArgumentException.class);
    }
}
