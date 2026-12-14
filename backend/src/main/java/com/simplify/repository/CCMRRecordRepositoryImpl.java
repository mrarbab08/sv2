package com.simplify.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CCMRRecordRepositoryImpl implements CCMRRecordRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.CCMRRecords (
            CCMRSheetUploadId, DistrictId, AcademicYearId, CalendarMonth,
            LocalId, FirstName, LastName, DateEntered,
            AcademyCode, Credits, CCMRMET, PlanA, PlanB, CreatedBy, UpdatedBy)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String UPDATE_SQL = """
        UPDATE dbo.CCMRRecords SET
            CCMRSheetUploadId = ?,
            DistrictId = ?,
            AcademicYearId = ?,
            CalendarMonth = ?,
            LocalId = ?,
            FirstName = ?,
            LastName = ?,
            DateEntered = ?,
            AcademyCode = ?,
            Credits = ?,
            CCMRMET = ?,
            PlanA = ?,
            PlanB = ?,
            UpdatedBy = ?,
            UpdatedAt = SYSUTCDATETIME()
        WHERE CCMRRecordId = ?
        """;

    private final JdbcTemplate jdbcTemplate;

    public CCMRRecordRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int batchInsertRecords(List<CCMRRecordWriteRow> rows, List<CCMRRecordWriteRow> duplicateRows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int inserted = 0;
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<CCMRRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            inserted += insertChunkWithFallback(chunk, duplicateRows);
        }
        return inserted;
    }

    @Override
    public void batchUpdateRecords(List<CCMRRecordWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<CCMRRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(UPDATE_SQL, chunk, chunk.size(), this::bindUpdate);
        }
    }

    private int insertChunkWithFallback(List<CCMRRecordWriteRow> chunk, List<CCMRRecordWriteRow> duplicateRows) {
        try {
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
            return chunk.size();
        } catch (DataAccessException batchFailure) {
            int inserted = 0;
            for (CCMRRecordWriteRow row : chunk) {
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

    private void bindInsert(PreparedStatement ps, CCMRRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.ccmrSheetUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.calendarMonth());
        ps.setString(5, row.localId());
        ps.setString(6, row.firstName());
        ps.setString(7, row.lastName());
        setDate(ps, 8, row.dateEntered());
        ps.setString(9, row.academyCode());
        setBigDecimal(ps, 10, row.credits());
        setBoolean(ps, 11, row.ccmrMet());
        ps.setString(12, row.planA());
        ps.setString(13, row.planB());
        ps.setString(14, row.createdBy());
        ps.setString(15, row.updatedBy());
    }

    private void bindUpdate(PreparedStatement ps, CCMRRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.ccmrSheetUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.calendarMonth());
        ps.setString(5, row.localId());
        ps.setString(6, row.firstName());
        ps.setString(7, row.lastName());
        setDate(ps, 8, row.dateEntered());
        ps.setString(9, row.academyCode());
        setBigDecimal(ps, 10, row.credits());
        setBoolean(ps, 11, row.ccmrMet());
        ps.setString(12, row.planA());
        ps.setString(13, row.planB());
        ps.setString(14, row.updatedBy());
        ps.setInt(15, row.ccmrRecordId());
    }

    private static void setBigDecimal(PreparedStatement ps, int index, BigDecimal value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DECIMAL);
        } else {
            ps.setBigDecimal(index, value);
        }
    }

    private static void setBoolean(PreparedStatement ps, int index, Boolean value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIT);
        } else {
            ps.setBoolean(index, value);
        }
    }

    private static void setDate(PreparedStatement ps, int index, LocalDate value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(value));
        }
    }

    private static Object[] toInsertArgs(CCMRRecordWriteRow row) {
        return new Object[]{
                row.ccmrSheetUploadId(),
                row.districtId(),
                row.academicYearId(),
                row.calendarMonth(),
                row.localId(),
                row.firstName(),
                row.lastName(),
                row.dateEntered() != null ? Date.valueOf(row.dateEntered()) : null,
                row.academyCode(),
                row.credits(),
                row.ccmrMet(),
                row.planA(),
                row.planB(),
                row.createdBy(),
                row.updatedBy()
        };
    }
}
