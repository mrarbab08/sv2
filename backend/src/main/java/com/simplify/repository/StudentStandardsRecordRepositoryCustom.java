package com.simplify.repository;

import java.util.List;

public interface StudentStandardsRecordRepositoryCustom {

    int batchInsertRecords(List<StudentStandardsRecordWriteRow> rows, List<StudentStandardsRecordWriteRow> duplicateRows);

    void batchUpdateRecords(List<StudentStandardsRecordWriteRow> rows);
}
