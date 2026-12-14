package com.simplify.repository;

import java.util.List;

public interface StudentStandardsColumnRepositoryCustom {

    void batchInsertColumns(List<StudentStandardsColumnWriteRow> rows, List<StudentStandardsColumnWriteRow> duplicateRows);

    void batchUpdateColumns(List<StudentStandardsColumnWriteRow> rows);
}
