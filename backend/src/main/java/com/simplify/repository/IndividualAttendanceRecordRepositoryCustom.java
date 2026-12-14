package com.simplify.repository;

import java.util.List;

/**
 * Custom repository methods for IndividualAttendanceRecords (JDBC batch insert/update).
 */
public interface IndividualAttendanceRecordRepositoryCustom {

    /**
     * Inserts rows in JDBC batches. On a batch constraint failure, retries that chunk row-by-row.
     *
     * @param duplicateRows output: rows that hit the unique constraint (only populated on per-row retry)
     * @return number of rows inserted
     */
    int batchInsertRecords(List<IndividualAttendanceRecordWriteRow> rows, List<IndividualAttendanceRecordWriteRow> duplicateRows);

    /** Updates rows in JDBC batches keyed by {@code individualAttendanceRecordId}. */
    void batchUpdateRecords(List<IndividualAttendanceRecordWriteRow> rows);
}
