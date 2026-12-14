package com.simplify.repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class StudentGrowthRecordRepositoryImpl implements StudentGrowthRecordRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.StudentGrowthRecords (
            GrowthSheetUploadId, AcademicYearId, QuarterCode, LocalId, DistrictId,
            CampusCode, GradeCode, SubjectCode, TeacherId, TestLang,
            STAAR, STAARPerLevel, QuarterScore, QuarterPerLevel, App, Meets, Masters, CS,
            Delta, Growth, HB1416, HB1416Delta, TotalGrowthForQuarter)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String UPDATE_SQL = """
        UPDATE dbo.StudentGrowthRecords SET
            GrowthSheetUploadId = ?,
            AcademicYearId = ?,
            QuarterCode = ?,
            LocalId = ?,
            DistrictId = ?,
            CampusCode = ?,
            GradeCode = ?,
            SubjectCode = ?,
            TeacherId = ?,
            TestLang = ?,
            STAAR = ?,
            STAARPerLevel = ?,
            QuarterScore = ?,
            QuarterPerLevel = ?,
            App = ?,
            Meets = ?,
            Masters = ?,
            CS = ?,
            Delta = ?,
            Growth = ?,
            HB1416 = ?,
            HB1416Delta = ?,
            TotalGrowthForQuarter = ?,
            UpdatedAt = SYSUTCDATETIME()
        WHERE StudentGrowthRecordId = ?
        """;

    private final JdbcTemplate jdbcTemplate;

    public StudentGrowthRecordRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int batchInsertRecords(List<StudentGrowthRecordWriteRow> rows, List<StudentGrowthRecordWriteRow> duplicateRows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int inserted = 0;
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<StudentGrowthRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            inserted += insertChunkWithFallback(chunk, duplicateRows);
        }
        return inserted;
    }

    @Override
    public void batchUpdateRecords(List<StudentGrowthRecordWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<StudentGrowthRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(UPDATE_SQL, chunk, chunk.size(), this::bindUpdate);
        }
    }

    private int insertChunkWithFallback(List<StudentGrowthRecordWriteRow> chunk, List<StudentGrowthRecordWriteRow> duplicateRows) {
        try {
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
            return chunk.size();
        } catch (DataAccessException batchFailure) {
            int inserted = 0;
            for (StudentGrowthRecordWriteRow row : chunk) {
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

    private void bindInsert(PreparedStatement ps, StudentGrowthRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.growthSheetUploadId());
        ps.setInt(2, row.academicYearId());
        ps.setString(3, row.quarterCode());
        ps.setString(4, row.localId());
        ps.setInt(5, row.districtId());
        ps.setString(6, row.campusCode());
        ps.setString(7, row.gradeCode());
        ps.setString(8, row.subjectCode());
        ps.setString(9, row.teacherId());
        ps.setString(10, row.testLang());
        setBigDecimal(ps, 11, row.staar());
        setTinyInt(ps, 12, row.staarPerLevel());
        setBigDecimal(ps, 13, row.quarterScore());
        setTinyInt(ps, 14, row.quarterPerLevel());
        setTinyInt(ps, 15, row.app());
        setTinyInt(ps, 16, row.meets());
        setTinyInt(ps, 17, row.masters());
        setBigDecimal(ps, 18, row.cs());
        setInteger(ps, 19, row.delta());
        setBigDecimal(ps, 20, row.growth());
        setBigDecimal(ps, 21, row.hb1416());
        setBigDecimal(ps, 22, row.hb1416Delta());
        setBigDecimal(ps, 23, row.totalGrowthForQuarter());
    }

    private void bindUpdate(PreparedStatement ps, StudentGrowthRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.growthSheetUploadId());
        ps.setInt(2, row.academicYearId());
        ps.setString(3, row.quarterCode());
        ps.setString(4, row.localId());
        ps.setInt(5, row.districtId());
        ps.setString(6, row.campusCode());
        ps.setString(7, row.gradeCode());
        ps.setString(8, row.subjectCode());
        ps.setString(9, row.teacherId());
        ps.setString(10, row.testLang());
        setBigDecimal(ps, 11, row.staar());
        setTinyInt(ps, 12, row.staarPerLevel());
        setBigDecimal(ps, 13, row.quarterScore());
        setTinyInt(ps, 14, row.quarterPerLevel());
        setTinyInt(ps, 15, row.app());
        setTinyInt(ps, 16, row.meets());
        setTinyInt(ps, 17, row.masters());
        setBigDecimal(ps, 18, row.cs());
        setInteger(ps, 19, row.delta());
        setBigDecimal(ps, 20, row.growth());
        setBigDecimal(ps, 21, row.hb1416());
        setBigDecimal(ps, 22, row.hb1416Delta());
        setBigDecimal(ps, 23, row.totalGrowthForQuarter());
        ps.setInt(24, row.studentGrowthRecordId());
    }

    private static void setBigDecimal(PreparedStatement ps, int index, java.math.BigDecimal value) throws SQLException {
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

    private static void setTinyInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.TINYINT);
        } else {
            ps.setInt(index, value);
        }
    }

    private static Object[] toInsertArgs(StudentGrowthRecordWriteRow row) {
        return new Object[]{
                row.growthSheetUploadId(),
                row.academicYearId(),
                row.quarterCode(),
                row.localId(),
                row.districtId(),
                row.campusCode(),
                row.gradeCode(),
                row.subjectCode(),
                row.teacherId(),
                row.testLang(),
                row.staar(),
                row.staarPerLevel(),
                row.quarterScore(),
                row.quarterPerLevel(),
                row.app(),
                row.meets(),
                row.masters(),
                row.cs(),
                row.delta(),
                row.growth(),
                row.hb1416(),
                row.hb1416Delta(),
                row.totalGrowthForQuarter()
        };
    }
}
