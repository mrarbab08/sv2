package com.simplify.repository;

import java.util.List;

/**
 * Custom repository methods for StudentGrowthRecords (JDBC batch insert/update).
 */
public interface StudentGrowthRecordRepositoryCustom {

    /**
     * Inserts rows in JDBC batches. On a batch constraint failure, retries that chunk row-by-row.
     *
     * @param duplicateRows output: rows that hit the unique constraint (only populated on per-row retry)
     * @return number of rows inserted
     */
    int batchInsertRecords(List<StudentGrowthRecordWriteRow> rows, List<StudentGrowthRecordWriteRow> duplicateRows);

    /** Updates rows in JDBC batches keyed by {@code studentGrowthRecordId}. */
    void batchUpdateRecords(List<StudentGrowthRecordWriteRow> rows);
}
