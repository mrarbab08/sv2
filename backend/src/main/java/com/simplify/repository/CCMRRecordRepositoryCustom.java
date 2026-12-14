package com.simplify.repository;

import java.util.List;

public interface CCMRRecordRepositoryCustom {

    int batchInsertRecords(List<CCMRRecordWriteRow> rows, List<CCMRRecordWriteRow> duplicateRows);

    void batchUpdateRecords(List<CCMRRecordWriteRow> rows);
}
