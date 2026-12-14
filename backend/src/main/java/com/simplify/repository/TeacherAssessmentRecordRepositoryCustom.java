package com.simplify.repository;

import java.util.List;

/**
 * Custom repository methods for TeacherAssessmentRecords (JDBC batch insert/update).
 */
public interface TeacherAssessmentRecordRepositoryCustom {

    /**
     * Inserts rows in JDBC batches. On a batch constraint failure, retries that chunk row-by-row.
     *
     * @param duplicateRows output: rows that hit the unique constraint (only populated on per-row retry)
     * @return number of rows inserted
     */
    int batchInsertRecords(List<TeacherAssessmentRecordWriteRow> rows, List<TeacherAssessmentRecordWriteRow> duplicateRows);

    /** Updates rows in JDBC batches keyed by {@code teacherAssessmentRecordId}. */
    void batchUpdateRecords(List<TeacherAssessmentRecordWriteRow> rows);
}
