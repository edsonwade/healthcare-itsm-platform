package com.itsupport.commandcenter.catalog.application;

import com.itsupport.commandcenter.catalog.domain.Category;
import com.itsupport.commandcenter.catalog.domain.CategoryRepository;
import com.itsupport.commandcenter.catalog.domain.PriorityRepository;
import com.itsupport.commandcenter.catalog.domain.TagRepository;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads of the catalog for the API and for other modules (ticket, knowledge, sla): priorities,
 * the category tree, tags, and the check that a subcategory belongs to its category.
 */
@Service
@Transactional(readOnly = true)
public class CatalogQueryService {

    private final PriorityRepository priorities;
    private final CategoryRepository categories;
    private final TagRepository tags;

    public CatalogQueryService(PriorityRepository priorities, CategoryRepository categories, TagRepository tags) {
        this.priorities = priorities;
        this.categories = categories;
        this.tags = tags;
    }

    /** P1 to P5, most urgent first. */
    public List<PriorityView> priorities() {
        return priorities.findAllByOrderBySortOrderAsc().stream().map(CatalogViews::priority).toList();
    }

    public PriorityView priority(String code) {
        return priorities.findByCode(code).map(CatalogViews::priority)
                .orElseThrow(() -> NotFoundException.of("Priority", code));
    }

    /**
     * Top-level categories with their subcategories, each level ordered by sort order then name.
     * Without {@code includeInactive}, inactive categories (and every subcategory under them) and
     * inactive subcategories are left out.
     */
    public List<CategoryView> categoryTree(boolean includeInactive) {
        List<Category> all = categories.findAllByOrderBySortOrderAscNameAsc().stream()
                .filter(category -> includeInactive || category.isActive())
                .toList();
        Map<UUID, List<CategoryView>> children = new LinkedHashMap<>();
        for (Category category : all) {
            if (category.isSubcategory()) {
                children.computeIfAbsent(category.getParentId(), parent -> new ArrayList<>())
                        .add(CatalogViews.category(category));
            }
        }
        return all.stream()
                .filter(category -> !category.isSubcategory())
                .map(category -> CatalogViews.category(category, children.getOrDefault(category.getId(), List.of())))
                .toList();
    }

    /** One category with all its subcategories (active or not), or one subcategory. */
    public CategoryView category(UUID id) {
        Category category = categories.findById(id).orElseThrow(() -> NotFoundException.of("Category", id));
        if (category.isSubcategory()) {
            return CatalogViews.category(category);
        }
        List<CategoryView> subcategories = categories.findAllByOrderBySortOrderAscNameAsc().stream()
                .filter(candidate -> candidate.belongsTo(category))
                .map(CatalogViews::category)
                .toList();
        return CatalogViews.category(category, subcategories);
    }

    public List<TagView> tags() {
        return tags.findAllByOrderByNameAsc().stream().map(CatalogViews::tag).toList();
    }

    public TagView tag(UUID id) {
        return tags.findById(id).map(CatalogViews::tag).orElseThrow(() -> NotFoundException.of("Tag", id));
    }

    /**
     * Checks a ticket or article classification: both empty, a top-level category alone, or a
     * top-level category with one of its own subcategories.
     *
     * @throws DomainRuleViolationException (422) when the pair is not a valid classification
     */
    public void requireValidClassification(UUID categoryId, UUID subcategoryId) {
        if (categoryId == null) {
            if (subcategoryId != null) {
                throw new DomainRuleViolationException("A subcategory needs its category.");
            }
            return;
        }
        Category category = categories.findById(categoryId)
                .orElseThrow(() -> new DomainRuleViolationException("The category does not exist."));
        if (category.isSubcategory()) {
            throw new DomainRuleViolationException("The category must be a top-level category, not a subcategory.");
        }
        if (subcategoryId == null) {
            return;
        }
        Category subcategory = categories.findById(subcategoryId)
                .orElseThrow(() -> new DomainRuleViolationException("The subcategory does not exist."));
        if (!subcategory.belongsTo(category)) {
            throw new DomainRuleViolationException("The subcategory does not belong to the category.");
        }
    }
}
