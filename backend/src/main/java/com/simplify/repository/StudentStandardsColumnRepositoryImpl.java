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
public class StudentStandardsColumnRepositoryImpl implements StudentStandardsColumnRepositoryCustom {

    private static final int JDBC_BATCH_SIZE = 500;

    private static final String INSERT_SQL = """
        INSERT INTO dbo.StudentStandardsColumns (
            StudentStandardsUploadId, DistrictId, AcademicYearId, QuarterCode,
            GradeCode, SubjectCode, StandardCode, SortOrder, ColumnIndex)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String UPDATE_SQL = """
        UPDATE dbo.StudentStandardsColumns SET
            StudentStandardsUploadId = ?,
            SortOrder = ?,
            ColumnIndex = ?,
            UpdatedAt = SYSUTCDATETIME()
        WHERE StudentStandardsColumnId = ?
        """;

    private final JdbcTemplate jdbcTemplate;

    public StudentStandardsColumnRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void batchInsertColumns(List<StudentStandardsColumnWriteRow> rows, List<StudentStandardsColumnWriteRow> duplicateRows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<StudentStandardsColumnWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            insertChunkWithFallback(chunk, duplicateRows);
        }
    }

    @Override
    public void batchUpdateColumns(List<StudentStandardsColumnWriteRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        for (int i = 0; i < rows.size(); i += JDBC_BATCH_SIZE) {
            List<StudentStandardsColumnWriteRow> chunk = rows.subList(i, Math.min(i + JDBC_BATCH_SIZE, rows.size()));
            jdbcTemplate.batchUpdate(UPDATE_SQL, chunk, chunk.size(), this::bindUpdate);
        }
    }

    private void insertChunkWithFallback(List<StudentStandardsColumnWriteRow> chunk, List<StudentStandardsColumnWriteRow> duplicateRows) {
        try {
            jdbcTemplate.batchUpdate(INSERT_SQL, chunk, chunk.size(), this::bindInsert);
        } catch (DataAccessException batchFailure) {
            for (StudentStandardsColumnWriteRow row : chunk) {
                try {
                    jdbcTemplate.update(INSERT_SQL, toInsertArgs(row));
                } catch (DuplicateKeyException duplicate) {
                    duplicateRows.add(row);
                }
            }
        }
    }

    private void bindInsert(PreparedStatement ps, StudentStandardsColumnWriteRow row) throws SQLException {
        ps.setInt(1, row.studentStandardsUploadId());
        ps.setInt(2, row.districtId());
        ps.setInt(3, row.academicYearId());
        ps.setString(4, row.quarterCode());
        ps.setString(5, row.gradeCode());
        ps.setString(6, row.subjectCode());
        ps.setString(7, row.standardCode());
        ps.setShort(8, row.sortOrder());
        if (row.columnIndex() == null) {
            ps.setNull(9, Types.SMALLINT);
        } else {
            ps.setShort(9, row.columnIndex());
        }
    }

    private void bindUpdate(PreparedStatement ps, StudentStandardsColumnWriteRow row) throws SQLException {
        ps.setInt(1, row.studentStandardsUploadId());
        ps.setShort(2, row.sortOrder());
        if (row.columnIndex() == null) {
            ps.setNull(3, Types.SMALLINT);
        } else {
            ps.setShort(3, row.columnIndex());
        }
        ps.setInt(4, row.studentStandardsColumnId());
    }

    private static Object[] toInsertArgs(StudentStandardsColumnWriteRow row) {
        return new Object[]{
                row.studentStandardsUploadId(),
                row.districtId(),
                row.academicYearId(),
                row.quarterCode(),
                row.gradeCode(),
                row.subjectCode(),
                row.standardCode(),
                row.sortOrder(),
                row.columnIndex()
        };
    }
}
