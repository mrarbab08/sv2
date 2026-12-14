package com.simplify.repository;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@Repository
public class StudentStandardsRecordRepositoryImpl implements StudentStandardsRecordRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.StudentStandardsRecords (
            StudentStandardsUploadId, DistrictId, AcademicYearId, QuarterCode,
            CampusCode, StudentId, LocalId, GradeCode, SubjectCode,
            TeacherIdExternal, StandardsJson, CreatedBy, UpdatedBy)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String UPDATE_SQL = """
        UPDATE dbo.StudentStandardsRecords SET
            StudentStandardsUploadId = ?,
            DistrictId = ?,
            AcademicYearId = ?,
            QuarterCode = ?,
            CampusCode = ?,
            StudentId = ?,
            LocalId = ?,
            GradeCode = ?,
            SubjectCode = ?,
            TeacherIdExternal = ?,
            StandardsJson = ?,
            UpdatedBy = ?,
            UpdatedAt = SYSUTCDATETIME()
        WHERE StudentStandardsRecordId = ?
        """;

    private final JdbcTemplate jdbcTemplate;

    public StudentStandardsRecordRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int batchInsertRecords(List<StudentStandardsRecordWriteRow> rows, List<StudentStandardsRecordWriteRow> duplicateRows) {
        if (rows.isEmpty()) {
            return 0;
        }
        int inserted = 0;
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<StudentStandardsRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            inserted += insertChunkWithFallback(chunk, duplicateRows);
        }
        return inserted;
    }

    @Override
    public void batchUpdateRecords(List<StudentStandardsRecordWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<StudentStandardsRecordWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(UPDATE_SQL, chunk, chunk.size(), this::bindUpdate);
        }
    }

    private int insertChunkWithFallback(List<StudentStandardsRecordWriteRow> chunk, List<StudentStandardsRecordWriteRow> duplicateRows) {
        try {
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
            return chunk.size();
        } catch (DataAccessException batchFailure) {
            int inserted = 0;
            for (StudentStandardsRecordWriteRow row : chunk) {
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

    private void bindInsert(PreparedStatement ps, StudentStandardsRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.studentStandardsUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.quarterCode());
        ps.setString(5, row.campusCode());
        ps.setInt(6, row.studentId());
        ps.setString(7, row.localId());
        ps.setString(8, row.gradeCode());
        ps.setString(9, row.subjectCode());
        setString(ps, 10, row.teacherIdExternal());
        ps.setString(11, row.standardsJson());
        ps.setString(12, row.createdBy());
        ps.setString(13, row.updatedBy());
    }

    private void bindUpdate(PreparedStatement ps, StudentStandardsRecordWriteRow row) throws SQLException {
        ps.setInt(1, row.studentStandardsUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.quarterCode());
        ps.setString(5, row.campusCode());
        ps.setInt(6, row.studentId());
        ps.setString(7, row.localId());
        ps.setString(8, row.gradeCode());
        ps.setString(9, row.subjectCode());
        setString(ps, 10, row.teacherIdExternal());
        ps.setString(11, row.standardsJson());
        ps.setString(12, row.updatedBy());
        ps.setInt(13, row.studentStandardsRecordId());
    }

    private static void setString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.NVARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    private static Object[] toInsertArgs(StudentStandardsRecordWriteRow row) {
        return new Object[]{
                row.studentStandardsUploadId(),
                row.districtId(),
                row.academicYearId(),
                row.quarterCode(),
                row.campusCode(),
                row.studentId(),
                row.localId(),
                row.gradeCode(),
                row.subjectCode(),
                row.teacherIdExternal(),
                row.standardsJson(),
                row.createdBy(),
                row.updatedBy()
        };
    }
}
