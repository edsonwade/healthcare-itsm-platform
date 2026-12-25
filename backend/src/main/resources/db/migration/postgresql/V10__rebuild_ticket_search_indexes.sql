-- V10 full-text search of tickets, investigations and resolutions.
-- Paired with db/migration/oracle/V10__rebuild_ticket_search_indexes.sql, which stops Oracle Text from
-- ignoring stop words and from indexing column names. PostgreSQL never did either: the 'simple'
-- configuration of V7 keeps every word and the search vectors hold column values only. Nothing
-- changes here; the file keeps the version numbers of both vendors equal (ADR-005).

SELECT 1;
