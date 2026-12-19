package com.itsupport.commandcenter.catalog.domain;

import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

/** A free label for tickets and articles ({@code tags}); names are unique regardless of case. */
@Entity
@Table(name = "tags")
public class Tag extends AuditedEntity {

    public static final int NAME_MAX = 50;
    public static final int COLOR_TOKEN_MAX = 30;

    @Column(name = "name", nullable = false, length = NAME_MAX)
    private String name;

    @Column(name = "color_token", length = COLOR_TOKEN_MAX)
    private String colorToken;

    /** For JPA only. */
    protected Tag() {
    }

    private Tag(UUID id, String name, String colorToken) {
        super(id);
        describe(name, colorToken);
    }

    public static Tag create(UUID id, String name, String colorToken) {
        return new Tag(id, name, colorToken);
    }

    public void update(String name, String colorToken) {
        describe(name, colorToken);
    }

    private void describe(String name, String colorToken) {
        Objects.requireNonNull(name, "name");
        String stripped = name.strip();
        if (stripped.isEmpty() || stripped.length() > NAME_MAX) {
            throw new IllegalArgumentException("name must have 1 to " + NAME_MAX + " characters");
        }
        String color = colorToken == null || colorToken.isBlank() ? null : colorToken.strip();
        if (color != null && color.length() > COLOR_TOKEN_MAX) {
            throw new IllegalArgumentException("colorToken must have at most " + COLOR_TOKEN_MAX + " characters");
        }
        this.name = stripped;
        this.colorToken = color;
    }

    public String getName() {
        return name;
    }

    public String getColorToken() {
        return colorToken;
    }
}
