package com.itsupport.archfixture.good.ticket.domain;

import com.itsupport.archfixture.good.shared.ReferenceFormat;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.UUID;

/** Architecture fixture (ArchitectureRulesTest): an entity using only domain, shared and JPA types. */
@Entity
public class Ticket {

    @Id
    private UUID id;

    private EasyVistaReference reference;

    protected Ticket() {
    }

    public Ticket(UUID id, String reference) {
        this.id = id;
        this.reference = new EasyVistaReference(ReferenceFormat.normalize(reference));
    }

    public UUID getId() {
        return id;
    }

    public EasyVistaReference getReference() {
        return reference;
    }
}
