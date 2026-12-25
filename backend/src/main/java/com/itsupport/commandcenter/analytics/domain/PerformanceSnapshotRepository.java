package com.itsupport.commandcenter.analytics.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Snapshots are only added and read: there is deliberately no way to change or delete one here. */
public interface PerformanceSnapshotRepository extends Repository<PerformanceSnapshot, UUID> {

    <S extends PerformanceSnapshot> S saveAndFlush(S snapshot);

    /** Snapshots of one analyst whose period starts between the dates (both included), oldest first. */
    List<PerformanceSnapshot> findByPeriodTypeAndAnalystIdAndPeriodStartBetweenOrderByPeriodStart(
            SnapshotPeriodType periodType, UUID analystId, LocalDate first, LocalDate last);

    /** The same for all analysts together. */
    List<PerformanceSnapshot> findByPeriodTypeAndAnalystIdIsNullAndPeriodStartBetweenOrderByPeriodStart(
            SnapshotPeriodType periodType, LocalDate first, LocalDate last);

    default List<PerformanceSnapshot> find(SnapshotPeriodType periodType, UUID analystId, LocalDate first,
            LocalDate last) {
        return analystId == null
                ? findByPeriodTypeAndAnalystIdIsNullAndPeriodStartBetweenOrderByPeriodStart(periodType, first, last)
                : findByPeriodTypeAndAnalystIdAndPeriodStartBetweenOrderByPeriodStart(periodType, analystId, first,
                        last);
    }
}
