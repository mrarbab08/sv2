/*
  Classroom Observation - academic-year scope migration
  -----------------------------------------------------
  Adds the selected academic year to the Classroom Observation teacher roster and upload audit,
  backfills every roster row only from verifiable S-implify data, and enforces one teacher ID per
  district + academic year at the database level.

  Safe to run repeatedly. It never deletes or rewrites another year's observations, history or
  teacher identity. Existing teacher internal IDs and Observations links are preserved.
*/
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET ARITHABORT ON;
SET NUMERIC_ROUNDABORT OFF;

BEGIN TRANSACTION;

/* ---------------------------------------------------------------- profile columns */
IF COL_LENGTH('dbo.ObservationTeacherProfiles', 'DistrictId') IS NULL
    ALTER TABLE dbo.ObservationTeacherProfiles ADD DistrictId INT NULL;
IF COL_LENGTH('dbo.ObservationTeacherProfiles', 'AcademicYearId') IS NULL
    ALTER TABLE dbo.ObservationTeacherProfiles ADD AcademicYearId INT NULL;
IF COL_LENGTH('dbo.ObservationTeacherProfiles', 'FirstName') IS NULL
    ALTER TABLE dbo.ObservationTeacherProfiles ADD FirstName NVARCHAR(200) NULL;
IF COL_LENGTH('dbo.ObservationTeacherProfiles', 'LastName') IS NULL
    ALTER TABLE dbo.ObservationTeacherProfiles ADD LastName NVARCHAR(200) NULL;
IF COL_LENGTH('dbo.ObservationTeacherProfiles', 'CreatedAt') IS NULL
    ALTER TABLE dbo.ObservationTeacherProfiles ADD CreatedAt DATETIME2 NULL;

/* New columns are referenced below; SQL Server resolves names at batch compile time. */
GO

/* The legacy key is TeacherId only. Drop it before backfilling so one teacher can hold a
   roster row for each academic year. The composite key is created after the verified backfill. */
IF EXISTS (
    SELECT 1 FROM sys.key_constraints
    WHERE parent_object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'PK_ObservationTeacherProfiles'
)
AND NOT EXISTS (
    SELECT 1
    FROM sys.index_columns ic
    JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
    WHERE ic.object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND ic.index_id = 1
      AND c.name = 'AcademicYearId'
)
BEGIN
    ALTER TABLE dbo.ObservationTeacherProfiles DROP CONSTRAINT PK_ObservationTeacherProfiles;
END;

/* ---------------------------------------------------------------- growth-data backfill */
;WITH src AS (
    SELECT
        s.DistrictId,
        s.AcademicYearId,
        LOWER(LTRIM(RTRIM(s.TeacherId))) AS ext,
        LTRIM(RTRIM(s.CampusCode)) AS campusCode,
        CASE
            WHEN UPPER(LTRIM(RTRIM(s.GradeCode))) IN ('K', 'KG', '0') THEN 'K'
            WHEN TRY_CONVERT(INT, LTRIM(RTRIM(s.GradeCode))) BETWEEN 1 AND 12
                THEN CAST(TRY_CONVERT(INT, LTRIM(RTRIM(s.GradeCode))) AS NVARCHAR(2))
            ELSE NULL
        END AS gradeCode,
        CASE
            WHEN UPPER(LTRIM(RTRIM(s.SubjectCode))) IN ('MATH', 'ALG1') THEN 'Math'
            WHEN UPPER(LTRIM(RTRIM(s.SubjectCode))) IN ('RLA', 'ENG1', 'ENG2', 'ELA') THEN 'RLA'
            ELSE NULL
        END AS subjectCode
    FROM dbo.StudentGrowthRecords s
    WHERE s.TeacherId IS NOT NULL
      AND LTRIM(RTRIM(s.TeacherId)) <> ''
),
years AS (
    SELECT DISTINCT DistrictId, AcademicYearId, ext FROM src
),
campusCounts AS (
    SELECT DistrictId, AcademicYearId, ext, campusCode, COUNT(*) AS n
    FROM src
    WHERE campusCode <> ''
    GROUP BY DistrictId, AcademicYearId, ext, campusCode
),
campusRank AS (
    SELECT DistrictId, AcademicYearId, ext, campusCode,
           ROW_NUMBER() OVER (PARTITION BY DistrictId, AcademicYearId, ext
                              ORDER BY n DESC, campusCode) AS rn
    FROM campusCounts
),
gradeSet AS (
    SELECT DISTINCT DistrictId, AcademicYearId, ext, gradeCode
    FROM src
    WHERE gradeCode IS NOT NULL
),
gradeAgg AS (
    SELECT DistrictId, AcademicYearId, ext,
           STRING_AGG(gradeCode, ',') WITHIN GROUP (
               ORDER BY CASE gradeCode WHEN 'K' THEN 0 ELSE CAST(gradeCode AS INT) END) AS grades
    FROM gradeSet
    GROUP BY DistrictId, AcademicYearId, ext
),
subjectSet AS (
    SELECT DISTINCT DistrictId, AcademicYearId, ext, subjectCode
    FROM src
    WHERE subjectCode IS NOT NULL
),
subjectAgg AS (
    SELECT DistrictId, AcademicYearId, ext,
           STRING_AGG(subjectCode, ',') WITHIN GROUP (
               ORDER BY CASE subjectCode WHEN 'Math' THEN 0 ELSE 1 END) AS subjects
    FROM subjectSet
    GROUP BY DistrictId, AcademicYearId, ext
),
core AS (
    SELECT y.DistrictId, y.AcademicYearId, y.ext,
           t.TeacherId, t.FirstName, t.LastName, t.TeacherIdExternal, t.IsActive,
           cr.campusCode, ga.grades, sa.subjects
    FROM years y
    JOIN dbo.Teachers t
      ON LOWER(LTRIM(RTRIM(t.TeacherIdExternal))) = y.ext
    LEFT JOIN campusRank cr
      ON cr.DistrictId = y.DistrictId AND cr.AcademicYearId = y.AcademicYearId
     AND cr.ext = y.ext AND cr.rn = 1
    LEFT JOIN gradeAgg ga
      ON ga.DistrictId = y.DistrictId AND ga.AcademicYearId = y.AcademicYearId AND ga.ext = y.ext
    LEFT JOIN subjectAgg sa
      ON sa.DistrictId = y.DistrictId AND sa.AcademicYearId = y.AcademicYearId AND sa.ext = y.ext
)
INSERT INTO dbo.ObservationTeacherProfiles
    (TeacherId, AcademicYearId, DistrictId, InstructorId, Email, TeaId, CampusId,
     GradesCsv, SubjectsCsv, Status, Source, FirstName, LastName, CreatedAt, UpdatedAt, UpdatedBy)
SELECT c.TeacherId, c.AcademicYearId, c.DistrictId, c.TeacherIdExternal, NULL, NULL,
       cam.CampusId, c.grades, c.subjects,
       CASE WHEN c.IsActive = 1 THEN 'active' ELSE 'inactive' END,
       LEFT(CONCAT('Backfilled from ', ay.YearLabel, ' growth data'), 200),
       c.FirstName, c.LastName, SYSUTCDATETIME(), SYSUTCDATETIME(), 'migration:year-scope'
FROM core c
JOIN dbo.AcademicYears ay ON ay.AcademicYearId = c.AcademicYearId
LEFT JOIN dbo.Campuses cam
  ON cam.DistrictId = c.DistrictId
 AND LTRIM(RTRIM(cam.CampusCode)) COLLATE Latin1_General_CI_AI
     = LTRIM(RTRIM(c.campusCode)) COLLATE Latin1_General_CI_AI
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ObservationTeacherProfiles p
    WHERE p.TeacherId = c.TeacherId AND p.AcademicYearId = c.AcademicYearId
);

/* ---------------------------------------------------------------- observation-only backfill */
;WITH obsSrc AS (
    SELECT
        o.DistrictId,
        o.AcademicYearId,
        o.TeacherId,
        LTRIM(RTRIM(oc.CampusCode)) AS campusCode,
        CASE
            WHEN UPPER(LTRIM(RTRIM(o.GradeCode))) IN ('K', 'KG', '0') THEN 'K'
            WHEN TRY_CONVERT(INT, LTRIM(RTRIM(o.GradeCode))) BETWEEN 1 AND 12
                THEN CAST(TRY_CONVERT(INT, LTRIM(RTRIM(o.GradeCode))) AS NVARCHAR(2))
            ELSE NULL
        END AS gradeCode,
        CASE
            WHEN UPPER(LTRIM(RTRIM(o.Subject))) IN ('MATH', 'ALG1') THEN 'Math'
            WHEN UPPER(LTRIM(RTRIM(o.Subject))) IN ('RLA', 'ENG1', 'ENG2', 'ELA') THEN 'RLA'
            ELSE NULL
        END AS subjectCode,
        o.CampusId,
        o.ObservationDate,
        o.ObservationId
    FROM dbo.Observations o
    LEFT JOIN dbo.Campuses oc ON oc.CampusId = o.CampusId
),
lastObs AS (
    SELECT DistrictId, AcademicYearId, TeacherId, CampusId,
           ROW_NUMBER() OVER (PARTITION BY DistrictId, AcademicYearId, TeacherId
                              ORDER BY ObservationDate DESC, ObservationId DESC) AS rn
    FROM obsSrc
),
obsSubjects AS (
    SELECT DistrictId, AcademicYearId, TeacherId,
           STRING_AGG(subjectCode, ',') WITHIN GROUP (
               ORDER BY CASE subjectCode WHEN 'Math' THEN 0 ELSE 1 END) AS subjects
    FROM (SELECT DISTINCT DistrictId, AcademicYearId, TeacherId, subjectCode
          FROM obsSrc WHERE subjectCode IS NOT NULL) d
    GROUP BY DistrictId, AcademicYearId, TeacherId
),
obsGrades AS (
    SELECT DistrictId, AcademicYearId, TeacherId,
           STRING_AGG(gradeCode, ',') WITHIN GROUP (
               ORDER BY CASE gradeCode WHEN 'K' THEN 0 ELSE CAST(gradeCode AS INT) END) AS grades
    FROM (SELECT DISTINCT DistrictId, AcademicYearId, TeacherId, gradeCode
          FROM obsSrc WHERE gradeCode IS NOT NULL) d
    GROUP BY DistrictId, AcademicYearId, TeacherId
)
INSERT INTO dbo.ObservationTeacherProfiles
    (TeacherId, AcademicYearId, DistrictId, InstructorId, Email, TeaId, CampusId,
     GradesCsv, SubjectsCsv, Status, Source, FirstName, LastName, CreatedAt, UpdatedAt, UpdatedBy)
SELECT DISTINCT lo.TeacherId, lo.AcademicYearId, lo.DistrictId, t.TeacherIdExternal, NULL, NULL,
       lo.CampusId, og.grades, os.subjects,
       CASE WHEN t.IsActive = 1 THEN 'active' ELSE 'inactive' END,
       LEFT(CONCAT('Backfilled from ', ay.YearLabel, ' observation data'), 200),
       t.FirstName, t.LastName, SYSUTCDATETIME(), SYSUTCDATETIME(), 'migration:year-scope'
FROM lastObs lo
JOIN dbo.Teachers t ON t.TeacherId = lo.TeacherId
JOIN dbo.AcademicYears ay ON ay.AcademicYearId = lo.AcademicYearId
LEFT JOIN obsSubjects os
  ON os.DistrictId = lo.DistrictId AND os.AcademicYearId = lo.AcademicYearId
 AND os.TeacherId = lo.TeacherId
LEFT JOIN obsGrades og
  ON og.DistrictId = lo.DistrictId AND og.AcademicYearId = lo.AcademicYearId
 AND og.TeacherId = lo.TeacherId
WHERE lo.rn = 1
  AND NOT EXISTS (
      SELECT 1 FROM dbo.ObservationTeacherProfiles p
      WHERE p.TeacherId = lo.TeacherId AND p.AcademicYearId = lo.AcademicYearId
  );

/* Refuse to guess a year if any profile row is still unmapped. */
IF EXISTS (SELECT 1 FROM dbo.ObservationTeacherProfiles WHERE DistrictId IS NULL OR AcademicYearId IS NULL)
BEGIN
    ROLLBACK TRANSACTION;
    THROW 51000, 'Year-scope migration stopped: ObservationTeacherProfiles contains rows without a verifiable DistrictId/AcademicYearId.', 1;
END;

/* ---------------------------------------------------------------- profile key + uniqueness */
IF EXISTS (
    SELECT 1 FROM sys.columns
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'AcademicYearId' AND is_nullable = 1
)
    ALTER TABLE dbo.ObservationTeacherProfiles ALTER COLUMN AcademicYearId INT NOT NULL;

IF EXISTS (
    SELECT 1 FROM sys.columns
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'DistrictId' AND is_nullable = 1
)
    ALTER TABLE dbo.ObservationTeacherProfiles ALTER COLUMN DistrictId INT NOT NULL;

IF NOT EXISTS (
    SELECT 1 FROM sys.key_constraints
    WHERE parent_object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'PK_ObservationTeacherProfiles'
)
    ALTER TABLE dbo.ObservationTeacherProfiles
        ADD CONSTRAINT PK_ObservationTeacherProfiles PRIMARY KEY (TeacherId, AcademicYearId);

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'UX_OTP_District_Year_Instructor'
)
    CREATE UNIQUE INDEX UX_OTP_District_Year_Instructor
        ON dbo.ObservationTeacherProfiles (DistrictId, AcademicYearId, InstructorId)
        WHERE InstructorId IS NOT NULL;

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'IX_OTP_District_Year_Campus'
)
    CREATE INDEX IX_OTP_District_Year_Campus
        ON dbo.ObservationTeacherProfiles (DistrictId, AcademicYearId, CampusId);

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'IX_OTP_District_Year_Teacher'
)
    CREATE INDEX IX_OTP_District_Year_Teacher
        ON dbo.ObservationTeacherProfiles (DistrictId, AcademicYearId, TeacherId);

/* ---------------------------------------------------------------- upload audit year */
IF COL_LENGTH('dbo.ObservationUploads', 'AcademicYearId') IS NULL
    ALTER TABLE dbo.ObservationUploads ADD AcademicYearId INT NULL;
GO

UPDATE u
SET AcademicYearId = (
    SELECT TOP 1 ay.AcademicYearId
    FROM dbo.AcademicYears ay
    WHERE u.UploadedAt >= CAST(ay.StartDate AS DATETIME2)
      AND u.UploadedAt < DATEADD(DAY, 1, CAST(ay.EndDate AS DATETIME2))
    ORDER BY ay.StartDate DESC
)
FROM dbo.ObservationUploads u
WHERE u.AcademicYearId IS NULL;

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationUploads')
      AND name = 'IX_OU_District_Year'
)
    CREATE INDEX IX_OU_District_Year
        ON dbo.ObservationUploads (DistrictId, AcademicYearId, UploadedAt);

COMMIT TRANSACTION;

/* ---------------------------------------------------------------- verification report */
SELECT 'profiles by year' AS report, ay.AcademicYearId, ay.YearLabel, COUNT(*) AS profile_rows
FROM dbo.ObservationTeacherProfiles p
JOIN dbo.AcademicYears ay ON ay.AcademicYearId = p.AcademicYearId
GROUP BY ay.AcademicYearId, ay.YearLabel
ORDER BY ay.AcademicYearId;

SELECT 'growth rows without a Teachers identity' AS report, COUNT(*) AS unmapped_rows
FROM dbo.StudentGrowthRecords s
WHERE s.TeacherId IS NOT NULL AND LTRIM(RTRIM(s.TeacherId)) <> ''
  AND NOT EXISTS (
      SELECT 1 FROM dbo.Teachers t
      WHERE LOWER(LTRIM(RTRIM(t.TeacherIdExternal))) = LOWER(LTRIM(RTRIM(s.TeacherId)))
  );

SELECT 'observations without a selected-year profile' AS report, COUNT(*) AS unmapped_rows
FROM dbo.Observations o
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ObservationTeacherProfiles p
    WHERE p.TeacherId = o.TeacherId AND p.AcademicYearId = o.AcademicYearId
);

SELECT 'upload rows without a verifiable year' AS report, COUNT(*) AS unmapped_rows
FROM dbo.ObservationUploads
WHERE AcademicYearId IS NULL;
