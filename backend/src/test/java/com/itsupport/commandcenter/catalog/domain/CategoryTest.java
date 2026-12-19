package com.itsupport.commandcenter.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CategoryTest {

    private final Category network = Category.createCategory(UUID.randomUUID(), "Network", null, 1);

    @Test
    void shouldCreateAnActiveTopLevelCategoryWithTrimmedText() {
        Category category = Category.createCategory(UUID.randomUUID(), "  Hardware ", "  Laptops and docks ", 2);

        assertThat(category.getParentId()).isNull();
        assertThat(category.isSubcategory()).isFalse();
        assertThat(category.isActive()).isTrue();
        assertThat(category.getName()).isEqualTo("Hardware");
        assertThat(category.getDescription()).isEqualTo("Laptops and docks");
        assertThat(category.getSortOrder()).isEqualTo(2);
    }

    @Test
    void shouldCreateASubcategoryThatBelongsToItsCategoryOnly() {
        Category vpn = Category.createSubcategory(UUID.randomUUID(), network, "VPN", " ", 1);
        Category hardware = Category.createCategory(UUID.randomUUID(), "Hardware", null, 2);

        assertThat(vpn.getParentId()).isEqualTo(network.getId());
        assertThat(vpn.isSubcategory()).isTrue();
        assertThat(vpn.getDescription()).isNull();
        assertThat(vpn.belongsTo(network)).isTrue();
        assertThat(vpn.belongsTo(hardware)).isFalse();
        assertThat(vpn.belongsTo(null)).isFalse();
        assertThat(network.belongsTo(network)).isFalse();
    }

    @Test
    void shouldRefuseASubcategoryUnderASubcategory() {
        Category vpn = Category.createSubcategory(UUID.randomUUID(), network, "VPN", null, 1);

        assertThatThrownBy(() -> Category.createSubcategory(UUID.randomUUID(), vpn, "Client", null, 1))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("A subcategory can only be added to a top-level category.");
    }

    @Test
    void shouldUpdateTheEditableFieldsAndKeepTheParent() {
        Category vpn = Category.createSubcategory(UUID.randomUUID(), network, "VPN", null, 1);

        vpn.update(" Remote access ", "Tunnels", 5, false);

        assertThat(vpn.getName()).isEqualTo("Remote access");
        assertThat(vpn.getDescription()).isEqualTo("Tunnels");
        assertThat(vpn.getSortOrder()).isEqualTo(5);
        assertThat(vpn.isActive()).isFalse();
        assertThat(vpn.getParentId()).isEqualTo(network.getId());
    }

    @Test
    void shouldRejectInvalidText() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> Category.createCategory(id, "   ", null, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Category.createCategory(id, "x".repeat(101), null, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Category.createCategory(id, "Ok", "d".repeat(501), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Category.createCategory(id, "Ok", null, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> network.update(null, null, 1, true))
                .isInstanceOf(NullPointerException.class);
    }
}
