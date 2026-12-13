package com.itsupport.commandcenter.shared.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AuditedTestTagRepository extends JpaRepository<AuditedTestTag, UUID> {
}
