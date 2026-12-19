package com.itsupport.commandcenter.catalog.domain;

import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * One of the five fixed ticket priorities P1-P5 ({@code ticket_priorities}), seeded by the V2
 * migration (SLA_ARCHITECTURE.md §1). Read-only for the application: no factory, no mutator, and
 * Hibernate never writes the row ({@link Immutable}).
 */
@Entity
@Immutable
@Table(name = "ticket_priorities")
public class Priority extends AuditedEntity {

    @Column(name = "code", nullable = false, length = 2)
    private String code;

    @Column(name = "label", nullable = false, length = 50)
    private String label;

    @Column(name = "level_name", nullable = false, length = 30)
    private String levelName;

    @Column(name = "color_token", nullable = false, length = 30)
    private String colorToken;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** For JPA only. */
    protected Priority() {
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getLevelName() {
        return levelName;
    }

    public String getColorToken() {
        return colorToken;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
