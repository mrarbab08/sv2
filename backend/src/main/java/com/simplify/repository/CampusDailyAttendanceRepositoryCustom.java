package com.simplify.repository;

import java.util.List;

/** Custom JDBC batch methods for {@code CampusDailyAttendance}. */
public interface CampusDailyAttendanceRepositoryCustom {

    void batchInsertRecords(List<CampusDailyAttendanceWriteRow> rows);
}
