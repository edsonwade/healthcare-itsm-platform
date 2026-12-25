-- V11 performance snapshots: a score component the period has no data for is stored empty instead of
-- as a made-up number (ADR-016). Its weight was shared among the others in overall_score.
-- Paired with db/migration/postgresql/V11__allow_unmeasured_components.sql.
-- Existing rows keep every value; overall_score stays mandatory.

ALTER TABLE performance_snapshots MODIFY (
    sla_component NULL,
    resolution_component NULL,
    quality_component NULL,
    effectiveness_component NULL,
    workload_component NULL
);
