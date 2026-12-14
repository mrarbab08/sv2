-- =============================================================================
-- Production: speed up /api/student-mobility/quarter-comparison (and upload-scoped growth reads)
-- Run once on existing DBs. Safe if indexes already exist (guards below).
-- =============================================================================

-- Covers: WHERE GrowthSheetUploadId = ? [AND CampusCode = ?] → DISTINCT LocalId
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = N'IX_StudentGrowthRecords_Upload_Campus_LocalId'
      AND object_id = OBJECT_ID(N'dbo.StudentGrowthRecords')
)
BEGIN
    CREATE INDEX IX_StudentGrowthRecords_Upload_Campus_LocalId
        ON dbo.StudentGrowthRecords (GrowthSheetUploadId, CampusCode, LocalId);
END
GO

-- Optional: drop redundant low-selectivity indexes if they exist (frees write cost).
-- Keep if you still have queries that filter only by CampusCode / GradeCode.
/*
IF EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_StudentGrowthRecords_CampusCode'
           AND object_id = OBJECT_ID(N'dbo.StudentGrowthRecords'))
    DROP INDEX IX_StudentGrowthRecords_CampusCode ON dbo.StudentGrowthRecords;

IF EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_StudentGrowthRecords_GradeCode'
           AND object_id = OBJECT_ID(N'dbo.StudentGrowthRecords'))
    DROP INDEX IX_StudentGrowthRecords_GradeCode ON dbo.StudentGrowthRecords;

-- Upload-only index is superseded by the composite above (leading key = GrowthSheetUploadId)
IF EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_StudentGrowthRecords_Upload'
           AND object_id = OBJECT_ID(N'dbo.StudentGrowthRecords'))
    DROP INDEX IX_StudentGrowthRecords_Upload ON dbo.StudentGrowthRecords;
*/
GO
