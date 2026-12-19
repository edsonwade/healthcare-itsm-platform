package com.itsupport.commandcenter.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.catalog.domain.Category;
import com.itsupport.commandcenter.catalog.domain.CategoryRepository;
import com.itsupport.commandcenter.catalog.domain.PriorityRepository;
import com.itsupport.commandcenter.catalog.domain.TagRepository;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The tree assembly and the classification rule (AC-1), without Spring or a database. */
class CatalogQueryServiceTest {

    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final CatalogQueryService service =
            new CatalogQueryService(mock(PriorityRepository.class), categories, mock(TagRepository.class));

    private final Category network = Category.createCategory(UUID.randomUUID(), "Network", null, 1);
    private final Category hardware = Category.createCategory(UUID.randomUUID(), "Hardware", null, 2);
    private final Category vpn = Category.createSubcategory(UUID.randomUUID(), network, "VPN", null, 1);
    private final Category wifi = Category.createSubcategory(UUID.randomUUID(), network, "Wi-Fi", null, 2);
    private final Category laptop = Category.createSubcategory(UUID.randomUUID(), hardware, "Laptop", null, 1);

    @BeforeEach
    void repository() {
        wifi.update("Wi-Fi", null, 2, false);
        // Ordered by sort order then name, as the repository query does.
        when(categories.findAllByOrderBySortOrderAscNameAsc()).thenReturn(List.of(laptop, network, vpn, hardware, wifi));
        for (Category category : List.of(network, hardware, vpn, wifi, laptop)) {
            when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        }
    }

    // ---------------------------------------------------------------- tree

    @Test
    void shouldNestSubcategoriesUnderTheirCategoryAndHideInactiveOnes() {
        List<CategoryView> tree = service.categoryTree(false);

        assertThat(tree).extracting(CategoryView::name).containsExactly("Network", "Hardware");
        assertThat(tree.get(0).subcategories()).extracting(CategoryView::name).containsExactly("VPN");
        assertThat(tree.get(1).subcategories()).extracting(CategoryView::name).containsExactly("Laptop");
        assertThat(tree.get(0).subcategories().get(0).parentId()).isEqualTo(network.getId());
    }

    @Test
    void shouldIncludeInactiveEntriesOnRequest() {
        List<CategoryView> tree = service.categoryTree(true);

        assertThat(tree.get(0).subcategories()).extracting(CategoryView::name).containsExactly("VPN", "Wi-Fi");
        assertThat(tree.get(0).subcategories().get(1).active()).isFalse();
    }

    @Test
    void shouldLeaveOutTheSubcategoriesOfAnInactiveCategory() {
        hardware.update("Hardware", null, 2, false);

        assertThat(service.categoryTree(false)).extracting(CategoryView::name).containsExactly("Network");
    }

    @Test
    void shouldReadOneCategoryWithAllItsSubcategories() {
        CategoryView view = service.category(network.getId());

        assertThat(view.subcategories()).extracting(CategoryView::name).containsExactly("VPN", "Wi-Fi");
        assertThat(service.category(vpn.getId()).subcategories()).isEmpty();
        UUID unknown = UUID.randomUUID();
        when(categories.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.category(unknown)).isInstanceOf(NotFoundException.class);
    }

    // ---------------------------------------------------------------- AC-1: subcategory belongs to category

    @Test
    void shouldAcceptAValidClassification() {
        assertThatCode(() -> service.requireValidClassification(null, null)).doesNotThrowAnyException();
        assertThatCode(() -> service.requireValidClassification(network.getId(), null)).doesNotThrowAnyException();
        assertThatCode(() -> service.requireValidClassification(network.getId(), vpn.getId()))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRefuseASubcategoryOfAnotherCategory() {
        assertThatThrownBy(() -> service.requireValidClassification(hardware.getId(), vpn.getId()))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The subcategory does not belong to the category.");
    }

    @Test
    void shouldRefuseATopLevelCategoryInTheSubcategorySlot() {
        assertThatThrownBy(() -> service.requireValidClassification(network.getId(), hardware.getId()))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The subcategory does not belong to the category.");
    }

    @Test
    void shouldRefuseASubcategoryInTheCategorySlot() {
        assertThatThrownBy(() -> service.requireValidClassification(vpn.getId(), null))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The category must be a top-level category, not a subcategory.");
    }

    @Test
    void shouldRefuseASubcategoryWithoutCategoryAndUnknownIds() {
        UUID unknown = UUID.randomUUID();
        when(categories.findById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireValidClassification(null, vpn.getId()))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("A subcategory needs its category.");
        assertThatThrownBy(() -> service.requireValidClassification(unknown, null))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The category does not exist.");
        assertThatThrownBy(() -> service.requireValidClassification(network.getId(), unknown))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The subcategory does not exist.");
    }
}
