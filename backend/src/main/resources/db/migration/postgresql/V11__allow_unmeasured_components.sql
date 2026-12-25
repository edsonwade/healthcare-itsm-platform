-- V11 performance snapshots: a score component the period has no data for is stored empty instead of
-- as a made-up number (ADR-016). Its weight was shared among the others in overall_score.
-- Paired with db/migration/oracle/V11__allow_unmeasured_components.sql.
-- Existing rows keep every value; overall_score stays mandatory.

ALTER TABLE performance_snapshots
    ALTER COLUMN sla_component DROP NOT NULL,
    ALTER COLUMN resolution_component DROP NOT NULL,
    ALTER COLUMN quality_component DROP NOT NULL,
    ALTER COLUMN effectiveness_component DROP NOT NULL,
    ALTER COLUMN workload_component DROP NOT NULL;
