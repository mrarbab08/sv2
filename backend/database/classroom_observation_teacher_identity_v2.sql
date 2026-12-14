/*
  Classroom Observation - teacher identity v2
  -------------------------------------------
  Alias storage used by the growth-upload roster sync and by manual CO entries.

  An Instructor ID can legitimately appear under more than one canonical name:
  the source sheets reused 16 IDs for different people or spelling variants.
  The uniqueness rule is therefore (district, year, canonical teacher, ID) and
  a plain lookup index covers ID-based reporting.

  Safe to run repeatedly. No existing row is deleted.
*/
SET NOCOUNT ON;
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;

IF OBJECT_ID(N'dbo.ObservationTeacherAliases', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ObservationTeacherAliases (
        AliasId        INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationTeacherAliases PRIMARY KEY,
        DistrictId     INT NOT NULL,
        AcademicYearId INT NOT NULL,
        TeacherId      INT NOT NULL,
        InstructorId   NVARCHAR(200) NOT NULL,
        InstructorName NVARCHAR(300) NULL,
        CampusId       INT NULL,
        GradesCsv      NVARCHAR(400) NULL,
        SubjectsCsv    NVARCHAR(400) NULL,
        Source         NVARCHAR(200) NULL,
        CreatedAt      DATETIME2 NOT NULL CONSTRAINT DF_OTA_CreatedAt DEFAULT SYSUTCDATETIME(),
        CreatedBy      NVARCHAR(100) NULL
    );
END

IF COL_LENGTH('dbo.ObservationTeacherAliases', 'InstructorName') IS NULL
    ALTER TABLE dbo.ObservationTeacherAliases ADD InstructorName NVARCHAR(300) NULL;

IF EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherAliases')
      AND name = 'UX_OTA_District_Year_Instructor'
)
    DROP INDEX UX_OTA_District_Year_Instructor ON dbo.ObservationTeacherAliases;

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherAliases')
      AND name = 'UX_OTA_Year_Teacher_Instructor'
)
    CREATE UNIQUE INDEX UX_OTA_Year_Teacher_Instructor
        ON dbo.ObservationTeacherAliases (DistrictId, AcademicYearId, TeacherId, InstructorId);

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherAliases')
      AND name = 'IX_OTA_Year_Instructor'
)
    CREATE INDEX IX_OTA_Year_Instructor
        ON dbo.ObservationTeacherAliases (DistrictId, AcademicYearId, InstructorId);

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherAliases')
      AND name = 'IX_OTA_Year_Teacher'
)
    CREATE INDEX IX_OTA_Year_Teacher
        ON dbo.ObservationTeacherAliases (DistrictId, AcademicYearId, TeacherId);

/* An Instructor ID can belong to more than one canonical name (16 such IDs in
   the 2025-2026 sheets), so the one-ID-per-year uniqueness on the roster rows
   contradicts the name-first identity rule. Replace it with a lookup index. */
IF EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'UX_OTP_District_Year_Instructor'
)
    DROP INDEX UX_OTP_District_Year_Instructor ON dbo.ObservationTeacherProfiles;

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID('dbo.ObservationTeacherProfiles')
      AND name = 'IX_OTP_Year_Instructor'
)
    CREATE INDEX IX_OTP_Year_Instructor
        ON dbo.ObservationTeacherProfiles (DistrictId, AcademicYearId, InstructorId);

SELECT 'aliases by year' AS report, AcademicYearId, COUNT(*) AS n
FROM dbo.ObservationTeacherAliases GROUP BY AcademicYearId ORDER BY AcademicYearId;
