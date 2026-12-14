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
public class TeacherAssessmentRecordRepositoryImpl implements TeacherAssessmentRecordRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.TeacherAssessmentRecords (
            TeacherAssessmentUploadId, DistrictId, AcademicYearId, EvaluationId, TeacherIdExternal,
            TeacherFirstName, TeacherLastName, Subjects, Grade, EvaluationDate,
            AppraiserFirstName, AppraiserLastName, AppraiserTitle, CampusCode,
            Walkthrough1Score, Walkthrough2Score, Walkthrough3Score,
            Observation1Score, Observation2Score, SummativeScore, AverageScore, CreatedBy, UpdatedBy)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String UPDATE_SQL = """
        UPDATE dbo.TeacherAssessmentRecords SET
            TeacherAssessmentUploadId = ?,
            DistrictId = ?,
            AcademicYearId = ?,
            EvaluationId = ?,
            TeacherIdExternal = ?,
            TeacherFirstName = ?,
            TeacherLastName = ?,
            Subjects = ?,
            Grade = ?,
            EvaluationDate = ?,
            AppraiserFirstName = ?,
            AppraiserLastName = ?,
            AppraiserTitle = ?,
            CampusCode = ?,
            Walkthrough1Score = ?,
            Walkthrough2Score = ?,
            Walkthrough3Score = ?,
            Observation1Score = ?,
            Observation2Score = ?,
            SummativeScore = ?,
            AverageScore = ?,
            UpdatedBy = ?,
            UpdatedAt = SYSUTCDATETIME()
        WHERE TeacherAssessmentRecordId = ?
        """;

    private final JdbcTemplate jdbcTemplate;

    public TeacherAssessmentRecordRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int batchInsertRecords(List<TeacherAssessmentRecordWriteRow> rows, List<TeacherAssessmentRecordWriteRow> duplicateRows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int inserted = 0;
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<TeacherAssessmentRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            inserted += insertChunkWithFallback(chunk, duplicateRows);
        }
        return inserted;
    }

    @Override
    public void batchUpdateRecords(List<TeacherAssessmentRecordWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<TeacherAssessmentRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(UPDATE_SQL, chunk, chunk.size(), this::bindUpdate);
        }
    }

    private int insertChunkWithFallback(List<TeacherAssessmentRecordWriteRow> chunk, List<TeacherAssessmentRecordWriteRow> duplicateRows) {
        try {
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
            return chunk.size();
        } catch (DataAccessException batchFailure) {
            int inserted = 0;
            for (TeacherAssessmentRecordWriteRow row : chunk) {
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

    private void bindInsert(PreparedStatement ps, TeacherAssessmentRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.teacherAssessmentUploadId());
        ps.setInt(2, row.districtId());
        setInteger(ps, 3, row.academicYearId());
        ps.setString(4, row.evaluationId());
        ps.setString(5, row.teacherIdExternal());
        ps.setString(6, row.teacherFirstName());
        ps.setString(7, row.teacherLastName());
        ps.setString(8, row.subjects());
        ps.setString(9, row.grade());
        setLocalDate(ps, 10, row.evaluationDate());
        ps.setString(11, row.appraiserFirstName());
        ps.setString(12, row.appraiserLastName());
        ps.setString(13, row.appraiserTitle());
        ps.setString(14, row.campusCode());
        setBigDecimal(ps, 15, row.walkthrough1Score());
        setBigDecimal(ps, 16, row.walkthrough2Score());
        setBigDecimal(ps, 17, row.walkthrough3Score());
        setBigDecimal(ps, 18, row.observation1Score());
        setBigDecimal(ps, 19, row.observation2Score());
        setBigDecimal(ps, 20, row.summativeScore());
        setBigDecimal(ps, 21, row.averageScore());
        ps.setString(22, row.createdBy());
        ps.setString(23, row.updatedBy());
    }

    private void bindUpdate(PreparedStatement ps, TeacherAssessmentRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.teacherAssessmentUploadId());
        ps.setInt(2, row.districtId());
        setInteger(ps, 3, row.academicYearId());
        ps.setString(4, row.evaluationId());
        ps.setString(5, row.teacherIdExternal());
        ps.setString(6, row.teacherFirstName());
        ps.setString(7, row.teacherLastName());
        ps.setString(8, row.subjects());
        ps.setString(9, row.grade());
        setLocalDate(ps, 10, row.evaluationDate());
        ps.setString(11, row.appraiserFirstName());
        ps.setString(12, row.appraiserLastName());
        ps.setString(13, row.appraiserTitle());
        ps.setString(14, row.campusCode());
        setBigDecimal(ps, 15, row.walkthrough1Score());
        setBigDecimal(ps, 16, row.walkthrough2Score());
        setBigDecimal(ps, 17, row.walkthrough3Score());
        setBigDecimal(ps, 18, row.observation1Score());
        setBigDecimal(ps, 19, row.observation2Score());
        setBigDecimal(ps, 20, row.summativeScore());
        setBigDecimal(ps, 21, row.averageScore());
        ps.setString(22, row.updatedBy());
        ps.setInt(23, row.teacherAssessmentRecordId());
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

    private static void setLocalDate(PreparedStatement ps, int index, LocalDate value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(value));
        }
    }

    private static Object[] toInsertArgs(TeacherAssessmentRecordWriteRow row) {
        return new Object[]{
                row.teacherAssessmentUploadId(),
                row.districtId(),
                row.academicYearId(),
                row.evaluationId(),
                row.teacherIdExternal(),
                row.teacherFirstName(),
                row.teacherLastName(),
                row.subjects(),
                row.grade(),
                row.evaluationDate() != null ? Date.valueOf(row.evaluationDate()) : null,
                row.appraiserFirstName(),
                row.appraiserLastName(),
                row.appraiserTitle(),
                row.campusCode(),
                row.walkthrough1Score(),
                row.walkthrough2Score(),
                row.walkthrough3Score(),
                row.observation1Score(),
                row.observation2Score(),
                row.summativeScore(),
                row.averageScore(),
                row.createdBy(),
                row.updatedBy()
        };
    }
}
