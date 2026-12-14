package com.simplify.repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IndividualAttendanceRecordRepositoryImpl implements IndividualAttendanceRecordRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.IndividualAttendanceRecords (
            IndividualAttendanceUploadId, DistrictId, AcademicYearId, QuarterCode,
            StudentId, LocalId, FirstName, LastName, MiddleName,
            TotalDaysMembership, TotalDaysAbsent, TotalPIA, CreatedBy, UpdatedBy)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String UPDATE_SQL = """
        UPDATE dbo.IndividualAttendanceRecords SET
            IndividualAttendanceUploadId = ?,
            DistrictId = ?,
            AcademicYearId = ?,
            QuarterCode = ?,
            StudentId = ?,
            LocalId = ?,
            FirstName = ?,
            LastName = ?,
            MiddleName = ?,
            TotalDaysMembership = ?,
            TotalDaysAbsent = ?,
            TotalPIA = ?,
            UpdatedBy = ?,
            UpdatedAt = SYSUTCDATETIME()
        WHERE IndividualAttendanceRecordId = ?
        """;

    private final JdbcTemplate jdbcTemplate;

    public IndividualAttendanceRecordRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int batchInsertRecords(List<IndividualAttendanceRecordWriteRow> rows, List<IndividualAttendanceRecordWriteRow> duplicateRows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int inserted = 0;
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<IndividualAttendanceRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            inserted += insertChunkWithFallback(chunk, duplicateRows);
        }
        return inserted;
    }

    @Override
    public void batchUpdateRecords(List<IndividualAttendanceRecordWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<IndividualAttendanceRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(UPDATE_SQL, chunk, chunk.size(), this::bindUpdate);
        }
    }

    private int insertChunkWithFallback(List<IndividualAttendanceRecordWriteRow> chunk, List<IndividualAttendanceRecordWriteRow> duplicateRows) {
        try {
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
            return chunk.size();
        } catch (DataAccessException batchFailure) {
            int inserted = 0;
            for (IndividualAttendanceRecordWriteRow row : chunk) {
                try {
                    jdbcTemplate.update(INSERT_SQL, toInsertArgs(row));
                    inserted++;
                } catch (DuplicateKeyException duplicate) {
                    duplicateRows.add(row);
                }
            }
            return inserted;
        }
    }

    private void bindInsert(PreparedStatement ps, IndividualAttendanceRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.individualAttendanceUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.quarterCode());
        setInteger(ps, 5, row.studentId());
        ps.setString(6, row.localId());
        ps.setString(7, row.firstName());
        ps.setString(8, row.lastName());
        ps.setString(9, row.middleName());
        setInteger(ps, 10, row.totalDaysMembership());
        setInteger(ps, 11, row.totalDaysAbsent());
        setBigDecimal(ps, 12, row.totalPia());
        ps.setString(13, row.createdBy());
        ps.setString(14, row.updatedBy());
    }

    private void bindUpdate(PreparedStatement ps, IndividualAttendanceRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.individualAttendanceUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.quarterCode());
        setInteger(ps, 5, row.studentId());
        ps.setString(6, row.localId());
        ps.setString(7, row.firstName());
        ps.setString(8, row.lastName());
        ps.setString(9, row.middleName());
        setInteger(ps, 10, row.totalDaysMembership());
        setInteger(ps, 11, row.totalDaysAbsent());
        setBigDecimal(ps, 12, row.totalPia());
        ps.setString(13, row.updatedBy());
        ps.setInt(14, row.individualAttendanceRecordId());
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

    private static Object[] toInsertArgs(IndividualAttendanceRecordWriteRow row) {
        return new Object[]{
                row.individualAttendanceUploadId(),
                row.districtId(),
                row.academicYearId(),
                row.quarterCode(),
                row.studentId(),
                row.localId(),
                row.firstName(),
                row.lastName(),
                row.middleName(),
                row.totalDaysMembership(),
                row.totalDaysAbsent(),
                row.totalPia(),
                row.createdBy(),
                row.updatedBy()
        };
    }
}
