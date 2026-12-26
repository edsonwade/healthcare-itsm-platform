package com.itsupport.commandcenter.identity.domain;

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
 * A support analyst ({@code analysts}). May exist without a login account; at most one analyst
 * per account ({@code uk_analysts_app_user_id}). The account is referenced by ID only.
 */
@Entity
@Table(name = "analysts")
public class Analyst extends AuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "app_user_id")
    private UUID appUserId;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "team_name", length = 100)
    private String teamName;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    /** For JPA only. */
    protected Analyst() {
    }

    private Analyst(UUID id, UUID appUserId, String fullName, String email, String teamName) {
        super(id);
        this.appUserId = appUserId;
        Objects.requireNonNull(fullName, "fullName");
        if (fullName.isBlank()) {
            throw new InvalidArgumentException("analyst.full-name.blank");
        }
        this.fullName = fullName.strip();
        // Oracle stores '' as NULL: blank optional text is normalized to null on both vendors.
        this.email = blankToNull(email);
        this.teamName = blankToNull(teamName);
        this.active = true;
    }

    /** Creates an active analyst; {@code appUserId} is null for an analyst without a login account. */
    public static Analyst create(UUID id, UUID appUserId, String fullName, String email, String teamName) {
        return new Analyst(id, appUserId, fullName, email, teamName);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getAppUserId() {
        return appUserId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getTeamName() {
        return teamName;
    }

    public boolean isActive() {
        return active;
    }
}
