package com.simplify.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CampusDailyAttendanceRepositoryImpl implements CampusDailyAttendanceRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.CampusDailyAttendance (
            CampusAttendanceUploadId, DistrictId, AcademicYearId, CampusCode, AttendanceDate,
            DayOfWeek, CampusADA, Enrollment, AbsentCount, EstimatedMissed, AbsGoal, StudentsAbsent,
            CreatedBy, UpdatedBy)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private final JdbcTemplate jdbcTemplate;

    public CampusDailyAttendanceRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void batchInsertRecords(List<CampusDailyAttendanceWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<CampusDailyAttendanceWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
        }
    }

    private void bindInsert(PreparedStatement ps, CampusDailyAttendanceWriteRow row) throws SQLException {
        ps.setInt(1, row.campusAttendanceUploadId());
        ps.setInt(2, row.districtId());
        setInteger(ps, 3, row.academicYearId());
        ps.setString(4, row.campusCode());
        ps.setDate(5, Date.valueOf(row.attendanceDate()));
        ps.setString(6, row.dayOfWeek());
        setBigDecimal(ps, 7, row.campusAda());
        setInteger(ps, 8, row.enrollment());
        setInteger(ps, 9, row.absentCount());
        setBigDecimal(ps, 10, row.estimatedMissed());
        setInteger(ps, 11, row.absGoal());
        setInteger(ps, 12, row.studentsAbsent());
        ps.setString(13, row.createdBy());
        ps.setString(14, row.updatedBy());
    }

    private static void setBigDecimal(PreparedStatement ps, int index, BigDecimal value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DECIMAL);
        } else {
            ps.setBigDecimal(index, value);
        }
    }

    private static void setInteger(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }
}
