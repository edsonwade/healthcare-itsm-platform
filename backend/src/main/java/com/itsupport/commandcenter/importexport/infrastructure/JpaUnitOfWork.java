package com.itsupport.commandcenter.importexport.infrastructure;

import com.itsupport.commandcenter.importexport.application.port.UnitOfWork;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

@Component
class JpaUnitOfWork implements UnitOfWork {

    private final EntityManager entityManager;

    JpaUnitOfWork(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
