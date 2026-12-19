package com.itsupport.commandcenter.catalog.application;

import com.itsupport.commandcenter.catalog.application.command.CreateCategoryCommand;
import com.itsupport.commandcenter.catalog.application.command.CreateTagCommand;
import com.itsupport.commandcenter.catalog.application.command.UpdateCategoryCommand;
import com.itsupport.commandcenter.catalog.application.command.UpdateTagCommand;
import com.itsupport.commandcenter.catalog.domain.Category;
import com.itsupport.commandcenter.catalog.domain.CategoryRepository;
import com.itsupport.commandcenter.catalog.domain.Tag;
import com.itsupport.commandcenter.catalog.domain.TagRepository;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catalog changes. Owner only (SECURITY_ARCHITECTURE.md §5: owner-only configuration): the filter
 * chain already keeps VIEWER out of writes, and {@code @PreAuthorize} refuses ANALYST here.
 *
 * <p>Name clashes are reported as 409 before the insert; the unique indexes stay the backstop for
 * concurrent writes. Updates carry the version the caller read and fail with 409 when it changed.
 */
@Service
@Transactional
@PreAuthorize("hasRole('OWNER')")
public class CatalogCommandService {

    private static final String CHANGED_DETAIL = " was changed by someone else. Reload it and try again.";

    private final CategoryRepository categories;
    private final TagRepository tags;
    private final UuidGenerator ids;

    public CatalogCommandService(CategoryRepository categories, TagRepository tags, UuidGenerator ids) {
        this.categories = categories;
        this.tags = tags;
        this.ids = ids;
    }

    // ---------------------------------------------------------------- categories

    public CategoryView createCategory(CreateCategoryCommand command) {
        UUID id = ids.next();
        Category category;
        if (command.parentId() == null) {
            requireUniqueCategoryName(null, command.name(), id);
            category = Category.createCategory(id, command.name(), command.description(), command.sortOrder());
        } else {
            Category parent = categories.findById(command.parentId())
                    .orElseThrow(() -> NotFoundException.of("Category", command.parentId()));
            category = Category.createSubcategory(id, parent, command.name(), command.description(),
                    command.sortOrder());
            requireUniqueCategoryName(parent.getId(), command.name(), id);
        }
        return CatalogViews.category(categories.save(category));
    }

    public CategoryView updateCategory(UpdateCategoryCommand command) {
        Category category = categories.findById(command.id())
                .orElseThrow(() -> NotFoundException.of("Category", command.id()));
        requireVersion("The category", category.getVersion(), command.expectedVersion());
        requireUniqueCategoryName(category.getParentId(), command.name(), category.getId());
        category.update(command.name(), command.description(), command.sortOrder(), command.active());
        categories.flush();
        return CatalogViews.category(category);
    }

    /** Only an unused category without subcategories can be deleted; otherwise deactivate it. */
    public void deleteCategory(UUID id) {
        Category category = categories.findById(id).orElseThrow(() -> NotFoundException.of("Category", id));
        if (categories.existsByParentId(id)) {
            throw new ConflictException("The category has subcategories. Delete them first, or deactivate it.");
        }
        try {
            categories.delete(category);
            categories.flush();
        } catch (DataIntegrityViolationException inUse) {
            throw new ConflictException("The category is used by tickets or articles. Deactivate it instead.");
        }
    }

    private void requireUniqueCategoryName(UUID parentId, String name, UUID ownId) {
        String stripped = name == null ? null : name.strip();
        boolean taken = parentId == null
                ? categories.existsByParentIdIsNullAndNameIgnoreCaseAndIdNot(stripped, ownId)
                : categories.existsByParentIdAndNameIgnoreCaseAndIdNot(parentId, stripped, ownId);
        if (taken) {
            throw new ConflictException(parentId == null
                    ? "A category named '" + stripped + "' already exists."
                    : "This category already has a subcategory named '" + stripped + "'.");
        }
    }

    // ---------------------------------------------------------------- tags

    public TagView createTag(CreateTagCommand command) {
        UUID id = ids.next();
        requireUniqueTagName(command.name(), id);
        return CatalogViews.tag(tags.save(Tag.create(id, command.name(), command.colorToken())));
    }

    public TagView updateTag(UpdateTagCommand command) {
        Tag tag = tags.findById(command.id()).orElseThrow(() -> NotFoundException.of("Tag", command.id()));
        requireVersion("The tag", tag.getVersion(), command.expectedVersion());
        requireUniqueTagName(command.name(), tag.getId());
        tag.update(command.name(), command.colorToken());
        tags.flush();
        return CatalogViews.tag(tag);
    }

    /** Only an unused tag can be deleted. */
    public void deleteTag(UUID id) {
        Tag tag = tags.findById(id).orElseThrow(() -> NotFoundException.of("Tag", id));
        try {
            tags.delete(tag);
            tags.flush();
        } catch (DataIntegrityViolationException inUse) {
            throw new ConflictException("The tag is used by tickets or articles. Remove it from them first.");
        }
    }

    private void requireUniqueTagName(String name, UUID ownId) {
        String stripped = name == null ? null : name.strip();
        if (tags.existsByNameIgnoreCaseAndIdNot(stripped, ownId)) {
            throw new ConflictException("A tag named '" + stripped + "' already exists.");
        }
    }

    private static void requireVersion(String what, Long stored, long expected) {
        if (!Objects.equals(stored, expected)) {
            throw new ConflictException(what + CHANGED_DETAIL);
        }
    }
}
