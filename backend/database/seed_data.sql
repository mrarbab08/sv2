-- =============================================================================
-- Seed Data
-- Run after complete_schema.sql
-- Upsert-based version using MERGE
-- =============================================================================

SET ANSI_NULLS ON;
-- GO
SET QUOTED_IDENTIFIER ON;
-- GO
SET NOCOUNT ON;
-- GO

-- =============================================================================
-- 1) STATES
-- =============================================================================

MERGE dbo.States AS target
USING (VALUES
    (N'tx', N'Texas', 1, N'Faranxs', N'Faranxs')
) AS source (StateCode, StateName, IsActive, CreatedBy, UpdatedBy)
ON target.StateCode = source.StateCode
WHEN MATCHED THEN
    UPDATE SET
        target.StateName = source.StateName,
        target.IsActive  = source.IsActive,
        target.UpdatedAt = SYSUTCDATETIME(),
        target.UpdatedBy = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (StateCode, StateName, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.StateCode, source.StateName, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 2) DISTRICTS
-- Assumption: State with StateCode = 'tx' exists (from States seed)
-- =============================================================================

MERGE dbo.Districts AS target
USING (
    SELECT
        s.StateId,
        v.DistrictName,
        v.DistrictCode,
        v.DistrictAbbreviation,
        v.IsActive,
        v.CreatedBy,
        v.UpdatedBy
    FROM (VALUES
        (N'Sheldon ISD', N'00001', N'sh', 1, N'Faranxs', N'Faranxs')
    ) v (DistrictName, DistrictCode, DistrictAbbreviation, IsActive, CreatedBy, UpdatedBy)
    CROSS JOIN dbo.States s
    WHERE s.StateCode = N'tx'
) AS source (StateId, DistrictName, DistrictCode, DistrictAbbreviation, IsActive, CreatedBy, UpdatedBy)
ON target.DistrictCode = source.DistrictCode
WHEN MATCHED THEN
    UPDATE SET
        target.StateId             = source.StateId,
        target.DistrictName        = source.DistrictName,
        target.DistrictAbbreviation = source.DistrictAbbreviation,
        target.IsActive            = source.IsActive,
        target.UpdatedAt           = SYSUTCDATETIME(),
        target.UpdatedBy           = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (StateId, DistrictName, DistrictCode, DistrictAbbreviation, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.StateId, source.DistrictName, source.DistrictCode, source.DistrictAbbreviation, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 3) ACADEMIC YEARS
-- =============================================================================

MERGE dbo.AcademicYears AS target
USING (VALUES
    (N'2025-2026', CAST(N'2025-08-01' AS DATE), CAST(N'2026-07-31' AS DATE), 1, N'Faranxs', N'Faranxs')
) AS source (YearLabel, StartDate, EndDate, IsActive, CreatedBy, UpdatedBy)
ON target.YearLabel = source.YearLabel
WHEN MATCHED THEN
    UPDATE SET
        target.StartDate = source.StartDate,
        target.EndDate   = source.EndDate,
        target.IsActive  = source.IsActive,
        target.UpdatedAt = SYSUTCDATETIME(),
        target.UpdatedBy = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (YearLabel, StartDate, EndDate, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.YearLabel, source.StartDate, source.EndDate, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 4) DISTRICT QUARTERS
-- Assumption: DistrictId = 1, AcademicYearId = 1 (2025-2026)
-- =============================================================================

MERGE dbo.DistrictQuarters AS target
USING (VALUES
    (1, 1, N'BOY', N'Quarter 1', CAST(N'2025-08-01' AS DATE), CAST(N'2025-11-20' AS DATE), 1, 1, N'Faranxs', N'Faranxs'),
    (1, 1, N'PA1', N'Quarter 2', CAST(N'2025-11-21' AS DATE), CAST(N'2026-01-10' AS DATE), 2, 1, N'Faranxs', N'Faranxs'),
    (1, 1, N'MOY', N'Quarter 3', CAST(N'2026-01-11' AS DATE), CAST(N'2026-04-15' AS DATE), 3, 1, N'Faranxs', N'Faranxs'),
    (1, 1, N'EOY', N'Quarter 4', CAST(N'2026-04-16' AS DATE), CAST(N'2026-07-31' AS DATE), 4, 1, N'Faranxs', N'Faranxs')
) AS source (DistrictId, AcademicYearId, QuarterCode, QuarterName, StartDate, EndDate, SortOrder, IsActive, CreatedBy, UpdatedBy)
ON target.DistrictId = source.DistrictId
   AND target.AcademicYearId = source.AcademicYearId
   AND target.QuarterCode = source.QuarterCode
WHEN MATCHED THEN
    UPDATE SET
        target.QuarterName = source.QuarterName,
        target.StartDate   = source.StartDate,
        target.EndDate     = source.EndDate,
        target.SortOrder   = source.SortOrder,
        target.IsActive    = source.IsActive,
        target.UpdatedAt   = SYSUTCDATETIME(),
        target.UpdatedBy   = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (DistrictId, AcademicYearId, QuarterCode, QuarterName, StartDate, EndDate, SortOrder, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.DistrictId, source.AcademicYearId, source.QuarterCode, source.QuarterName, source.StartDate, source.EndDate, source.SortOrder, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 5) ROLES
-- =============================================================================

SET IDENTITY_INSERT dbo.Roles ON;

MERGE dbo.Roles AS target
USING (VALUES
    (1, N'SuperAdmin',    N'Full system access'),
    (2, N'DistrictAdmin', N'District-level admin'),
    (3, N'Principal',     N'Principal (campus-level admin)'),
    (4, N'Teacher',       N'Teacher access')
) AS source (RoleId, RoleName, Description)
ON target.RoleName = source.RoleName
WHEN MATCHED THEN
    UPDATE SET target.Description = source.Description
WHEN NOT MATCHED BY TARGET THEN
    INSERT (RoleId, RoleName, Description)
    VALUES (source.RoleId, source.RoleName, source.Description);

SET IDENTITY_INSERT dbo.Roles OFF;
-- GO

-- =============================================================================
-- 6) USERS
-- Password hash below = "password" (bcrypt)
-- =============================================================================

INSERT INTO dbo.Users (Email, [Password], DisplayName, FirstName, LastName, IsActive)
VALUES
    (N'admin@example.com', N'$2a$10$REPLACE_WITH_YOUR_OWN_BCRYPT_HASH', N'Faranxs', N'Faran', N'Anxs', 1);
-- GO

-- =============================================================================
-- 7) USER ROLE ASSIGNMENTS (Faranxs — SuperAdmin + DistrictAdmin)
-- Assumes: stateId = 1 (Texas), districtId = 1 (Sheldon ISD)
-- Principal assignment is seeded after campuses (section 9).
-- =============================================================================

INSERT INTO dbo.UserRoleAssignments (UserId, RoleId, RoleDescription, stateId, DistrictId, CampusId, TeacherId, IsActive)
SELECT u.UserId, r.RoleId, r.Description, 1, NULL, NULL, NULL, 1
FROM dbo.Users u
CROSS JOIN dbo.Roles r
WHERE u.Email = N'admin@example.com'
  AND r.RoleName = N'SuperAdmin';
-- GO

INSERT INTO dbo.UserRoleAssignments (UserId, RoleId, RoleDescription, stateId, DistrictId, CampusId, TeacherId, IsActive)
SELECT u.UserId, r.RoleId, r.Description, 1, 1, NULL, NULL, 1
FROM dbo.Users u
CROSS JOIN dbo.Roles r
WHERE u.Email = N'admin@example.com'
  AND r.RoleName = N'DistrictAdmin';
-- GO

-- =============================================================================
-- 8) CAMPUS CATE-- GORIES
-- =============================================================================

MERGE dbo.CampusCategories AS target
USING (VALUES
    (N'ES',  N'ELEMENTARY SCHOOL', 1, N'faranxs', N'faranxs'),
    (N'MS',  N'MIDDLE SCHOOL', 1, N'faranxs', N'faranxs'),
    (N'HS',  N'HIGH SCHOOL', 1, N'faranxs', N'faranxs'),
    (N'ECA', N'EARLY CHILDHOOD ACADEMY', 1, N'faranxs', N'faranxs')
) AS source (CategoryCode, CategoryName, IsActive, CreatedBy, UpdatedBy)
ON target.CategoryCode = source.CategoryCode
WHEN MATCHED THEN
    UPDATE SET
        target.CategoryName = source.CategoryName,
        target.IsActive     = source.IsActive,
        target.UpdatedAt    = SYSUTCDATETIME(),
        target.UpdatedBy    = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (CategoryCode, CategoryName, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.CategoryCode, source.CategoryName, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 8b) ACCOUNTABILITY CUT POINTS (STAAR Performance + Academic Growth)
-- TEA A-F chart: Elem → ES (+ ECA same as Elem), Middle → MS, HS/K-12 → HS. AEA skipped.
-- Per district (DistrictId = 1 for seed). AcademicYearId NULL = default set for all years.
-- =============================================================================

MERGE dbo.AccountabilityCutPoints AS target
USING (
    SELECT
        1 AS DistrictId,
        v.Domain,
        cc.CampusCategoryId,
        v.LetterGrade,
        v.MinScore,
        CAST(NULL AS INT) AS AcademicYearId,  -- NULL = default for all academic years
        1 AS IsActive,
        N'faranxs' AS CreatedBy,
        N'faranxs' AS UpdatedBy
    FROM (VALUES
        -- STAAR Performance (Elem = ES + ECA)
        (N'STAAR_PERFORMANCE', N'ES',  'A', CAST(60 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ES',  'B', CAST(53 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ES',  'C', CAST(41 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ES',  'D', CAST(35 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ECA', 'A', CAST(60 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ECA', 'B', CAST(53 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ECA', 'C', CAST(41 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'ECA', 'D', CAST(35 AS DECIMAL(5,2))),
        -- STAAR Performance (Middle = MS)
        (N'STAAR_PERFORMANCE', N'MS',  'A', CAST(60 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'MS',  'B', CAST(49 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'MS',  'C', CAST(38 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'MS',  'D', CAST(32 AS DECIMAL(5,2))),
        -- STAAR Performance (HS/K-12 = HS)
        (N'STAAR_PERFORMANCE', N'HS',  'A', CAST(60 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'HS',  'B', CAST(53 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'HS',  'C', CAST(41 AS DECIMAL(5,2))),
        (N'STAAR_PERFORMANCE', N'HS',  'D', CAST(35 AS DECIMAL(5,2))),
        -- Academic Growth (Elem = ES + ECA)
        (N'ACADEMIC_GROWTH',   N'ES',  'A', CAST(80 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ES',  'B', CAST(71 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ES',  'C', CAST(63 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ES',  'D', CAST(56 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ECA', 'A', CAST(80 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ECA', 'B', CAST(71 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ECA', 'C', CAST(63 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'ECA', 'D', CAST(56 AS DECIMAL(5,2))),
        -- Academic Growth (Middle = MS)
        (N'ACADEMIC_GROWTH',   N'MS',  'A', CAST(80 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'MS',  'B', CAST(68 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'MS',  'C', CAST(61 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'MS',  'D', CAST(55 AS DECIMAL(5,2))),
        -- Academic Growth (HS/K-12 = HS)
        (N'ACADEMIC_GROWTH',   N'HS',  'A', CAST(85 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'HS',  'B', CAST(74 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'HS',  'C', CAST(68 AS DECIMAL(5,2))),
        (N'ACADEMIC_GROWTH',   N'HS',  'D', CAST(62 AS DECIMAL(5,2)))
    ) AS v (Domain, CategoryCode, LetterGrade, MinScore)
    INNER JOIN dbo.CampusCategories cc ON cc.CategoryCode = v.CategoryCode
) AS source (DistrictId, Domain, CampusCategoryId, LetterGrade, MinScore, AcademicYearId, IsActive, CreatedBy, UpdatedBy)
ON target.DistrictId = source.DistrictId
   AND target.Domain = source.Domain
   AND target.CampusCategoryId = source.CampusCategoryId
   AND target.LetterGrade = source.LetterGrade
   AND (
        (target.AcademicYearId IS NULL AND source.AcademicYearId IS NULL)
        OR target.AcademicYearId = source.AcademicYearId
   )
WHEN MATCHED THEN
    UPDATE SET
        target.MinScore   = source.MinScore,
        target.IsActive   = source.IsActive,
        target.UpdatedAt  = SYSUTCDATETIME(),
        target.UpdatedBy  = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (DistrictId, Domain, CampusCategoryId, LetterGrade, MinScore, AcademicYearId, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.DistrictId, source.Domain, source.CampusCategoryId, source.LetterGrade, source.MinScore,
            source.AcademicYearId, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 9) CAMPUSES
-- Assumption: DistrictId = 1 exists
-- =============================================================================

MERGE dbo.Campuses AS target
USING (
    SELECT
        1 AS DistrictId,
        cc.CampusCategoryId,
        v.CampusCode,
        v.CampusIdExternal,
        v.CampusName,
        N'faranxs' AS CreatedBy,
        N'faranxs' AS UpdatedBy
    FROM (VALUES
        (N'RE',   N'101924102', N'Royalwood Elementary',                  N'ES'),
        (N'ME',   N'101924104', N'Monahan Elementary',                    N'ES'),
        (N'SE',   N'101924108', N'Sheldon Elementary',                    N'ES'),
        (N'9K',   N'101924113', N'9th Grade Center',                      N'HS'),
        (N'CE',   N'101924109', N'H.M. Carroll Elementary',               N'ES'),
        (N'GE',   N'101924111', N'Garrett Elementary',                    N'ES'),
        (N'LE',   N'101924112', N'Sheldon Lake Elementary',               N'ES'),
        (N'KMS',  N'101924041', N'C.E. King Middle School',               N'MS'),
        (N'NMS',  N'101924043', N'Null Middle School',                    N'MS'),
        (N'KHS',  N'101924001', N'C.E. King High School',                 N'HS'),
        (N'ECHS', N'101924014', N'Early College High School',             N'HS'),
        (N'KASE', N'101924012', N'KASE',                                  N'HS'),
        (N'SECA', N'101924110', N'Sheldon Early Childhood Academy',       N'ECA'),
        (N'CECA', N'101924107', N'Stephanie Cravens Early Childhood',     N'ECA')
    ) v (CampusCode, CampusIdExternal, CampusName, CategoryCode)
    INNER JOIN dbo.CampusCategories cc
        ON cc.CategoryCode = v.CategoryCode
) AS source
ON  target.DistrictId = source.DistrictId
AND target.CampusCode = source.CampusCode
WHEN MATCHED THEN
    UPDATE SET
        target.CampusCategoryId = source.CampusCategoryId,
        target.CampusIdExternal = source.CampusIdExternal,
        target.CampusName       = source.CampusName,
        target.UpdatedAt        = SYSUTCDATETIME(),
        target.UpdatedBy         = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (DistrictId, CampusCategoryId, CampusCode, CampusIdExternal, CampusName, CreatedBy, UpdatedBy)
    VALUES (source.DistrictId, source.CampusCategoryId, source.CampusCode, source.CampusIdExternal, source.CampusName, source.CreatedBy, source.UpdatedBy);
-- GO

-- Principal (Faranxs — first campus in district 1)
INSERT INTO dbo.UserRoleAssignments (UserId, RoleId, RoleDescription, stateId, DistrictId, CampusId, TeacherId, IsActive)
SELECT u.UserId, r.RoleId, r.Description, 1, 1, c.CampusId, NULL, 1
FROM dbo.Users u
CROSS JOIN dbo.Roles r
CROSS JOIN (
    SELECT TOP (1) CampusId
    FROM dbo.Campuses
    WHERE DistrictId = 1
    ORDER BY CampusCode
) c
WHERE u.Email = N'admin@example.com'
  AND r.RoleName = N'Principal';
-- GO

-- =============================================================================
-- 10) SUBJECTS
-- Extended-area subjects (Arts, CTE, Elective, etc.) are seeded with IsActive = 0.
-- Core assessment subjects remain IsActive = 1.
-- =============================================================================

MERGE dbo.Subjects AS target
USING (VALUES
    (N'ALG1',     N'Algebra I',                           CAST(1 AS BIT)),
    (N'ARTS',     N'Arts',                                CAST(0 AS BIT)),
    (N'BIO',      N'Biology',                             CAST(1 AS BIT)),
    (N'CTE',      N'Career & Technical Education',        CAST(0 AS BIT)),
    (N'ELECT',    N'Elective',                            CAST(0 AS BIT)),
    (N'ENG1',     N'English I',                           CAST(1 AS BIT)),
    (N'ENG2',     N'English II',                          CAST(1 AS BIT)),
    (N'LANGARTS', N'Language Arts',                       CAST(0 AS BIT)),
    (N'LOTE',     N'Languages Other Than English',        CAST(0 AS BIT)),
    (N'MATH',     N'Math',                                CAST(1 AS BIT)),
    (N'OTHER',    N'Other',                               CAST(0 AS BIT)),
    (N'PE',       N'Physical Education',                  CAST(0 AS BIT)),
    (N'READ',     N'Reading',                             CAST(0 AS BIT)),
    (N'RLA',      N'RLA',                                 CAST(1 AS BIT)),
    (N'SCIENCE',  N'Science',                             CAST(1 AS BIT)),
    (N'SOCIAL',   N'Social Studies',                      CAST(1 AS BIT)),
    (N'SPED',     N'Special Education',                   CAST(0 AS BIT)),
    (N'USHIST',   N'US History',                          CAST(1 AS BIT))
) AS source (SubjectCode, SubjectName, IsActive)
ON target.SubjectCode = source.SubjectCode
WHEN MATCHED THEN
    UPDATE SET
        target.SubjectName = source.SubjectName,
        target.IsActive    = source.IsActive,
        target.UpdatedAt   = SYSUTCDATETIME()
WHEN NOT MATCHED BY TARGET THEN
    INSERT (SubjectCode, SubjectName, IsActive)
    VALUES (source.SubjectCode, source.SubjectName, source.IsActive);
-- GO

-- =============================================================================
-- 10b) DISTRICT SUBJECTS
-- Links all dbo.Subjects rows to Sheldon ISD (DistrictCode = '00001'), regardless of Subjects.IsActive.
-- =============================================================================

MERGE dbo.DistrictSubjects AS target
USING (
    SELECT
        d.DistrictId,
        s.SubjectId,
        CAST(1 AS BIT) AS IsActive,
        N'Faranxs'       AS CreatedBy,
        N'Faranxs'       AS UpdatedBy
    FROM dbo.Districts d
    CROSS JOIN dbo.Subjects s
    WHERE d.DistrictCode = N'00001'
) AS source (DistrictId, SubjectId, IsActive, CreatedBy, UpdatedBy)
ON target.DistrictId = source.DistrictId AND target.SubjectId = source.SubjectId
WHEN MATCHED THEN
    UPDATE SET
        target.IsActive  = source.IsActive,
        target.UpdatedAt = SYSUTCDATETIME(),
        target.UpdatedBy = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (DistrictId, SubjectId, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.DistrictId, source.SubjectId, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 10b) DISTRICT ACADEMIES (DistrictId = 1 — Sheldon ISD CCMR career academy codes)
-- =============================================================================

MERGE dbo.DistrictAcademies AS target
USING (VALUES
    (1, N'ACE',  N'Agricultural Careers in Education Academy',                          1, 1, N'Faranxs', N'Faranxs'),
    (1, N'ECH',  N'Sheldon Early College High School',                                   2, 1, N'Faranxs', N'Faranxs'),
    (1, N'ECHS', N'Sheldon Early College High School',                                   3, 1, N'Faranxs', N'Faranxs'),
    (1, N'FBL',  N'Future Business Leaders Academy',                                      4, 1, N'Faranxs', N'Faranxs'),
    (1, N'KASE', N'King Academic School of Excellence',                                  5, 1, N'Faranxs', N'Faranxs'),
    (1, N'MED',  N'Medicine, Experience, Dedication Academy',                            6, 1, N'Faranxs', N'Faranxs'),
    (1, N'PSL',  N'Public Service Leaders Academy',                                      7, 1, N'Faranxs', N'Faranxs'),
    (1, N'STE',  N'Science, Technology, Engineering Academy (part of STEAM)',           8, 1, N'Faranxs', N'Faranxs'),
    (1, N'TST',  N'Technology, Science & Trades Academy (used internally with STE/STEAM)', 9, 1, N'Faranxs', N'Faranxs')
) AS source (DistrictId, AcademyCode, AcademyName, SortOrder, IsActive, CreatedBy, UpdatedBy)
ON target.DistrictId = source.DistrictId AND target.AcademyCode = source.AcademyCode
WHEN MATCHED THEN
    UPDATE SET
        target.AcademyName = source.AcademyName,
        target.SortOrder   = source.SortOrder,
        target.IsActive    = source.IsActive,
        target.UpdatedAt   = SYSUTCDATETIME(),
        target.UpdatedBy   = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (DistrictId, AcademyCode, AcademyName, SortOrder, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.DistrictId, source.AcademyCode, source.AcademyName, source.SortOrder, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO

-- =============================================================================
-- 11) GRADES
-- Fixed: Kindergarten uses GradeCode = 'K'
-- =============================================================================

MERGE dbo.Grades AS target
USING (VALUES
    (N'PRE-K', N'PRE-K',  0),
    (N'K',     N'K',      1),
    (N'1',     N'1',      2),
    (N'2',     N'2',      3),
    (N'3',     N'3',      4),
    (N'4',     N'4',      5),
    (N'5',     N'5',      6),
    (N'6',     N'6',      7),
    (N'7',     N'7',      8),
    (N'8',     N'8',      9),
    (N'9',     N'9',      10),
    (N'10',    N'10',     11),
    (N'11',    N'11',     12),
    (N'12',    N'12',     13)
) AS source (GradeCode, GradeName, SortOrder)
ON target.GradeCode = source.GradeCode
WHEN MATCHED THEN
    UPDATE SET
        target.GradeName = source.GradeName,
        target.SortOrder = source.SortOrder
WHEN NOT MATCHED BY TARGET THEN
    INSERT (GradeCode, GradeName, SortOrder)
    VALUES (source.GradeCode, source.GradeName, source.SortOrder);
-- GO

-- =============================================================================
-- 12) CAMPUS GRADES (DistrictId = 1 — grades offered per campus)
-- Assumption: Campuses and Grades seeds applied for district 1
-- =============================================================================

MERGE dbo.CampusGrades AS target
USING (
    SELECT
        c.DistrictId,
        c.CampusId,
        g.GradeId,
        CAST(1 AS BIT) AS IsActive,
        N'Faranxs'     AS CreatedBy,
        N'Faranxs'     AS UpdatedBy
    FROM dbo.Campuses c
    INNER JOIN dbo.CampusCategories cc ON cc.CampusCategoryId = c.CampusCategoryId
    INNER JOIN dbo.Grades g ON g.GradeCode IN (N'PRE-K', N'K', N'1', N'2', N'3', N'4', N'5')
    WHERE c.DistrictId = 1
      AND cc.CategoryCode = N'ES'

    UNION ALL

    SELECT c.DistrictId, c.CampusId, g.GradeId, CAST(1 AS BIT), N'Faranxs', N'Faranxs'
    FROM dbo.Campuses c
    INNER JOIN dbo.CampusCategories cc ON cc.CampusCategoryId = c.CampusCategoryId
    INNER JOIN dbo.Grades g ON g.GradeCode IN (N'6', N'7', N'8')
    WHERE c.DistrictId = 1
      AND cc.CategoryCode = N'MS'

    UNION ALL

    SELECT c.DistrictId, c.CampusId, g.GradeId, CAST(1 AS BIT), N'Faranxs', N'Faranxs'
    FROM dbo.Campuses c
    INNER JOIN dbo.Grades g ON g.GradeCode IN (N'9', N'10', N'11', N'12')
    WHERE c.DistrictId = 1
      AND c.CampusCode IN (N'KHS', N'ECHS', N'KASE')

    UNION ALL

    SELECT c.DistrictId, c.CampusId, g.GradeId, CAST(1 AS BIT), N'Faranxs', N'Faranxs'
    FROM dbo.Campuses c
    INNER JOIN dbo.Grades g ON g.GradeCode = N'9'
    WHERE c.DistrictId = 1
      AND c.CampusCode = N'9K'

    UNION ALL

    SELECT c.DistrictId, c.CampusId, g.GradeId, CAST(1 AS BIT), N'Faranxs', N'Faranxs'
    FROM dbo.Campuses c
    INNER JOIN dbo.CampusCategories cc ON cc.CampusCategoryId = c.CampusCategoryId
    INNER JOIN dbo.Grades g ON g.GradeCode IN (N'PRE-K', N'K')
    WHERE c.DistrictId = 1
      AND cc.CategoryCode = N'ECA'
) AS source (DistrictId, CampusId, GradeId, IsActive, CreatedBy, UpdatedBy)
ON target.CampusId = source.CampusId AND target.GradeId = source.GradeId
WHEN MATCHED THEN
    UPDATE SET
        target.DistrictId = source.DistrictId,
        target.IsActive   = source.IsActive,
        target.UpdatedAt  = SYSUTCDATETIME(),
        target.UpdatedBy  = source.UpdatedBy
WHEN NOT MATCHED BY TARGET THEN
    INSERT (DistrictId, CampusId, GradeId, IsActive, CreatedBy, UpdatedBy)
    VALUES (source.DistrictId, source.CampusId, source.GradeId, source.IsActive, source.CreatedBy, source.UpdatedBy);
-- GO