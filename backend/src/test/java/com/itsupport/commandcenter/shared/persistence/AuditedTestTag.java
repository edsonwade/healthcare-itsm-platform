package com.itsupport.commandcenter.shared.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** Test-only entity on the real {@code tags} table, to exercise {@link AuditedEntity}. */
@Entity
@Table(name = "tags")
class AuditedTestTag extends AuditedEntity {

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    protected AuditedTestTag() {
    }

    AuditedTestTag(UUID id, String name) {
        super(id);
        this.name = name;
    }

    String getName() {
        return name;
    }

    void rename(String newName) {
        this.name = newName;
    }
}
