package com.itsupport.commandcenter.catalog.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A ticket category or subcategory ({@code ticket_categories}). The tree has two levels: a
 * category has no parent; a subcategory's parent is a category, never another subcategory. The
 * parent is fixed at creation, so a ticket's subcategory keeps belonging to the ticket's category.
 *
 * <p>Names are unique per parent regardless of case ({@code uk_ticket_categories_name}).
 * Categories in use are deactivated rather than deleted.
 */
@Entity
@Table(name = "ticket_categories")
public class Category extends AuditedEntity {

    public static final int NAME_MAX = 100;
    public static final int DESCRIPTION_MAX = 500;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "parent_id", updatable = false)
    private UUID parentId;

    @Column(name = "name", nullable = false, length = NAME_MAX)
    private String name;

    @Column(name = "description", length = DESCRIPTION_MAX)
    private String description;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** For JPA only. */
    protected Category() {
    }

    private Category(UUID id, UUID parentId, String name, String description, int sortOrder) {
        super(id);
        this.parentId = parentId;
        this.active = true;
        describe(name, description, sortOrder);
    }

    /** A new, active top-level category. */
    public static Category createCategory(UUID id, String name, String description, int sortOrder) {
        return new Category(id, null, name, description, sortOrder);
    }

    /** A new, active subcategory of {@code parent}, which must be a top-level category. */
    public static Category createSubcategory(UUID id, Category parent, String name, String description,
            int sortOrder) {
        Objects.requireNonNull(parent, "parent");
        if (parent.isSubcategory()) {
            throw new DomainRuleViolationException("subcategory.parent-not-top-level");
        }
        return new Category(id, parent.getId(), name, description, sortOrder);
    }

    /** Changes the editable fields; the parent never changes. */
    public void update(String name, String description, int sortOrder, boolean active) {
        describe(name, description, sortOrder);
        this.active = active;
    }

    /** True when this is a subcategory whose parent is {@code category}. */
    public boolean belongsTo(Category category) {
        return category != null && parentId != null && parentId.equals(category.getId());
    }

    public boolean isSubcategory() {
        return parentId != null;
    }

    private void describe(String name, String description, int sortOrder) {
        Objects.requireNonNull(name, "name");
        String stripped = name.strip();
        if (stripped.isEmpty() || stripped.length() > NAME_MAX) {
            throw new InvalidArgumentException("field.name.length", NAME_MAX);
        }
        // Oracle stores '' as NULL: blank optional text is normalized to null on both vendors.
        String text = description == null || description.isBlank() ? null : description.strip();
        if (text != null && text.length() > DESCRIPTION_MAX) {
            throw new InvalidArgumentException("field.description.length", DESCRIPTION_MAX);
        }
        if (sortOrder < 0) {
            throw new InvalidArgumentException("category.sort-order.negative");
        }
        this.name = stripped;
        this.description = text;
        this.sortOrder = sortOrder;
    }

    public UUID getParentId() {
        return parentId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public boolean isActive() {
        return active;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
