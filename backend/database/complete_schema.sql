-- =============================================================================
-- Growth Sheet / Education Management - SQL Server Database Schema
-- Prerequisites: States, Districts, Campuses, Quarters, Academic Years, Users
-- Rule 1: Growth sheet uploads per quarter, parsed into Students, Teachers, Growth records
-- Rule 2: Rawscores sheet per academic year; used to calculate STAAR Per Level, Quarter Per Level
-- Rules 3–4: CCMR sheet per month; rows inserted when LocalId matches dbo.Students in district with grade 9+
--
-- Scale / multi-tenant: Multiple districts. Per district: 4–6 quarters per year; per quarter
-- ~40K+ student rows district-wide (individual attendance; growth can be higher with multiple subjects
-- per student). Students and teachers are scoped by Campus (Campuses.DistrictId); growth data by
-- GrowthSheetUploads (DistrictId, AcademicYearId, QuarterCode). All growth tables support filtering by district.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. LOOKUP / REFERENCE TABLES
-- -----------------------------------------------------------------------------
-- Skip creation if schema already applied (idempotent run).
-- If States already exists, run section 4g manually (lines with StudentStandards) or drop_all_tables.sql first.
IF OBJECT_ID(N'dbo.States', N'U') IS NULL
BEGIN
-- USA States (Admin creates)
CREATE TABLE dbo.States (
    StateId        INT IDENTITY(1,1) NOT NULL,
    StateCode      NVARCHAR(2) NOT NULL,   -- e.g. TX, CA
    StateName      NVARCHAR(100) NOT NULL,
    IsActive       BIT NOT NULL DEFAULT 1,
    CreatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy      NVARCHAR(50) NULL,
    UpdatedBy      NVARCHAR(50) NULL,
    CONSTRAINT PK_States PRIMARY KEY (StateId),
    CONSTRAINT UQ_States_Code UNIQUE (StateCode)
);

-- Districts (Admin creates against State)
CREATE TABLE dbo.Districts (
    DistrictId     INT IDENTITY(1,1) NOT NULL,
    StateId        INT NOT NULL,
    DistrictName   NVARCHAR(200) NOT NULL,
    DistrictCode   NVARCHAR(50) NULL,
    DistrictAbbreviation NVARCHAR(200) NULL,
    DistrictPhone  NVARCHAR(50) NULL,
    DistrictLogo   NVARCHAR(100) NULL,
    DistrictTimeZone NVARCHAR(50) NULL,
    IsActive       BIT NOT NULL DEFAULT 1,
    CreatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy      NVARCHAR(50) NULL,
    UpdatedBy      NVARCHAR(50) NULL,
    CONSTRAINT PK_Districts PRIMARY KEY (DistrictId),
    CONSTRAINT UQ_Districts_Code UNIQUE (DistrictCode),
    CONSTRAINT FK_Districts_State FOREIGN KEY (StateId) REFERENCES dbo.States(StateId)
);

-- Campus categories (Elementary School, High School, etc.)
CREATE TABLE dbo.CampusCategories (
    CampusCategoryId   INT IDENTITY(1,1) NOT NULL,
    CategoryName       NVARCHAR(100) NOT NULL,  -- Elementary School, High School, etc.
    CategoryCode       NVARCHAR(10) NULL,       -- Optional code
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_CampusCategories PRIMARY KEY (CampusCategoryId),
    CONSTRAINT UQ_CampusCategories_Code UNIQUE (CategoryCode)
);

-- Campuses (Admin creates against District; category, code RE/ME, optional Campus ID)
CREATE TABLE dbo.Campuses (
    CampusId           INT IDENTITY(1,1) NOT NULL,
    DistrictId         INT NOT NULL,
    CampusCategoryId   INT NOT NULL,
    CampusCode         NVARCHAR(50) NOT NULL,   -- RE, ME, etc. (50 for sheet codes / FK from staging tables)
    CampusIdExternal   NVARCHAR(50) NULL,       -- Admin-input Campus ID (from district system)
    CampusName         NVARCHAR(200) NOT NULL,
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_Campuses PRIMARY KEY (CampusId),
    CONSTRAINT FK_Campuses_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_Campuses_Category FOREIGN KEY (CampusCategoryId) REFERENCES dbo.CampusCategories(CampusCategoryId),
    CONSTRAINT UQ_Campuses_District_CampusCode UNIQUE (DistrictId, CampusCode)
);

-- Academic year sets (2024-2025, 2025-2026, etc.)
CREATE TABLE dbo.AcademicYears (
    AcademicYearId     INT IDENTITY(1,1) NOT NULL,
    YearLabel          NVARCHAR(20) NOT NULL,  -- 2024-2025, 2025-2026
    StartDate          DATE NOT NULL,          -- e.g. 2024-08-01 (first day of academic year)
    EndDate            DATE NOT NULL,          -- e.g. 2025-07-31 (last day of academic year)
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_AcademicYears PRIMARY KEY (AcademicYearId),
    CONSTRAINT UQ_AcademicYears_Label UNIQUE (YearLabel),
    CONSTRAINT CK_AcademicYears_EndDate CHECK (EndDate > StartDate)
);

-- Quarter definitions per District and Academic Year (e.g. BOY, PA1, MOY, EOY)
-- Each district may define a different quarter count/codes per school year.
-- StartDate/EndDate define the quarter window (use year 1900 for month/day template; year is applied from academic year for "current quarter" logic).
CREATE TABLE dbo.DistrictQuarters (
    DistrictQuarterId  INT IDENTITY(1,1) NOT NULL,
    DistrictId         INT NOT NULL,
    AcademicYearId     INT NOT NULL,
    QuarterCode        NVARCHAR(20) NOT NULL,  -- BOY, PA1, PA2, MOY, PA3, PA4, PA5, EOY (shown on frontend)
    QuarterName        NVARCHAR(100) NULL,     -- Optional long name, e.g. Beginning of Year, Progress Assessment 1
    StartDate          DATE NOT NULL,          -- Quarter start (e.g. 1900-08-01 = Aug 1; month/day used with academic year)
    EndDate            DATE NOT NULL,           -- Quarter end (e.g. 1900-10-15 = Oct 15)
    SortOrder          INT NOT NULL DEFAULT 1,
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_DistrictQuarters PRIMARY KEY (DistrictQuarterId),
    CONSTRAINT FK_DistrictQuarters_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_DistrictQuarters_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT CK_DistrictQuarters_EndDate CHECK (EndDate >= StartDate),
    CONSTRAINT UQ_DistrictQuarters_District_Year_Quarter UNIQUE (DistrictId, AcademicYearId, QuarterCode)
);

-- -----------------------------------------------------------------------------
-- How the system knows "which quarter we're in" (current quarter from date)
-- -----------------------------------------------------------------------------
-- Academic year is defined by StartDate and EndDate (e.g. 2024-08-01 to 2025-07-31).
-- For "current quarter" logic, use YEAR(StartDate) and YEAR(EndDate) from AcademicYears when resolving quarter start into the academic year.
-- For a given DistrictId, AcademicYearId, and a date (e.g. today):
--   1. Get district quarters for that academic year ordered by SortOrder.
--   2. For each quarter, resolve StartDate to a date in that academic year (use MONTH/DAY of quarter StartDate; year = YEAR(ay.StartDate) if MONTH >= 8 else YEAR(ay.EndDate)).
--   3. Current quarter = the quarter whose resolved start date is <= today and is the latest such.
-- Frontend: display QuarterCode (BOY, PA1, MOY, EOY, etc.) as the quarter label.

-- A-F accountability cut points (STAAR Performance + Academic Growth) by district + campus category.
-- TEA chart: Elem → ES (+ ECA same as Elem), Middle → MS, HS/K-12 → HS. AEA not seeded.
-- Each district owns its own cut scores. AcademicYearId NULL = default for all years.
CREATE TABLE dbo.AccountabilityCutPoints (
    AccountabilityCutPointId INT IDENTITY(1,1) NOT NULL,
    DistrictId               INT NOT NULL,
    Domain                   NVARCHAR(30) NOT NULL,   -- STAAR_PERFORMANCE | ACADEMIC_GROWTH
    CampusCategoryId         INT NOT NULL,
    LetterGrade              NVARCHAR(1) NOT NULL,     -- A | B | C | D
    MinScore                 DECIMAL(5,2) NOT NULL,    -- minimum score (%) for this letter grade
    AcademicYearId           INT NULL,                -- NULL = default cut points for all years
    IsActive                 BIT NOT NULL DEFAULT 1,
    CreatedAt                DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy                NVARCHAR(50) NULL,
    UpdatedBy                NVARCHAR(50) NULL,
    CONSTRAINT PK_AccountabilityCutPoints PRIMARY KEY (AccountabilityCutPointId),
    CONSTRAINT FK_ACP_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_ACP_CampusCategory FOREIGN KEY (CampusCategoryId) REFERENCES dbo.CampusCategories(CampusCategoryId),
    CONSTRAINT FK_ACP_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT CK_ACP_Domain CHECK (Domain IN (N'STAAR_PERFORMANCE', N'ACADEMIC_GROWTH')),
    CONSTRAINT CK_ACP_LetterGrade CHECK (LetterGrade IN ('A', 'B', 'C', 'D')),
    CONSTRAINT CK_ACP_MinScore CHECK (MinScore >= 0 AND MinScore <= 100)
);

CREATE UNIQUE INDEX UQ_ACP_Default_District_Domain_Category_Grade
    ON dbo.AccountabilityCutPoints (DistrictId, Domain, CampusCategoryId, LetterGrade)
    WHERE AcademicYearId IS NULL;

CREATE UNIQUE INDEX UQ_ACP_Year_District_Domain_Category_Grade
    ON dbo.AccountabilityCutPoints (DistrictId, Domain, CampusCategoryId, LetterGrade, AcademicYearId)
    WHERE AcademicYearId IS NOT NULL;

CREATE INDEX IX_ACP_District_Category_Domain ON dbo.AccountabilityCutPoints (DistrictId, CampusCategoryId, Domain);

-- Subjects (RLA, Math, Science, etc.) - can be seeded
CREATE TABLE dbo.Subjects (
    SubjectId      INT IDENTITY(1,1) NOT NULL,
    SubjectCode    NVARCHAR(20) NOT NULL,
    SubjectName    NVARCHAR(100) NOT NULL,
    IsActive       BIT NOT NULL DEFAULT 1,
    CreatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy      NVARCHAR(50) NULL,
    UpdatedBy      NVARCHAR(50) NULL,
    CONSTRAINT PK_Subjects PRIMARY KEY (SubjectId),
    CONSTRAINT UQ_Subjects_Code UNIQUE (SubjectCode)
);

-- Subjects enabled per district (subset of global dbo.Subjects catalog)
CREATE TABLE dbo.DistrictSubjects (
    DistrictSubjectId  INT IDENTITY(1,1) NOT NULL,
    DistrictId         INT NOT NULL,
    SubjectId          INT NOT NULL,
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_DistrictSubjects PRIMARY KEY (DistrictSubjectId),
    CONSTRAINT FK_DistrictSubjects_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_DistrictSubjects_Subject FOREIGN KEY (SubjectId) REFERENCES dbo.Subjects(SubjectId),
    CONSTRAINT UQ_DistrictSubjects_District_Subject UNIQUE (DistrictId, SubjectId)
);

-- Career academies per district (CCMR sheet "Academy" column; code → full name)
CREATE TABLE dbo.DistrictAcademies (
    DistrictAcademyId  INT IDENTITY(1,1) NOT NULL,
    DistrictId         INT NOT NULL,
    AcademyCode        NVARCHAR(20) NOT NULL,   -- ACE, ECH, ECHS, FBL, KASE, MED, PSL, STE, TST
    AcademyName        NVARCHAR(200) NOT NULL,  -- display name
    SortOrder          INT NOT NULL DEFAULT 1,
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_DistrictAcademies PRIMARY KEY (DistrictAcademyId),
    CONSTRAINT FK_DistrictAcademies_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT UQ_DistrictAcademies_District_Code UNIQUE (DistrictId, AcademyCode)
);

-- Grades (K, 1, 2, ... 12) - shared; campus association via CampusGrades if needed
CREATE TABLE dbo.Grades (
    GradeId        INT IDENTITY(1,1) NOT NULL,
    GradeCode      NVARCHAR(10) NOT NULL,  -- K, 1, 2, ..., 12
    GradeName      NVARCHAR(50) NULL,
    SortOrder      TINYINT NOT NULL DEFAULT 0,
    IsActive       BIT NOT NULL DEFAULT 1,
    CreatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy      NVARCHAR(50) NULL,
    UpdatedBy      NVARCHAR(50) NULL,
    CONSTRAINT PK_Grades PRIMARY KEY (GradeId),
    CONSTRAINT UQ_Grades_Code UNIQUE (GradeCode)
);

-- Grades offered at a campus (optional: if only some grades per campus)
CREATE TABLE dbo.CampusGrades (
    CampusGradeId  INT IDENTITY(1,1) NOT NULL,
    DistrictId     INT NOT NULL,
    CampusId       INT NOT NULL,
    GradeId        INT NOT NULL,
    IsActive       BIT NOT NULL DEFAULT 1,
    CreatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy      NVARCHAR(50) NULL,
    UpdatedBy      NVARCHAR(50) NULL,
    CONSTRAINT PK_CampusGrades PRIMARY KEY (CampusGradeId),
    CONSTRAINT FK_CampusGrades_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses(CampusId),
    CONSTRAINT FK_CampusGrades_Grade FOREIGN KEY (GradeId) REFERENCES dbo.Grades(GradeId),
    CONSTRAINT UQ_CampusGrades UNIQUE (CampusId, GradeId)
);

-- -----------------------------------------------------------------------------
-- 2. USERS & ROLES
-- -----------------------------------------------------------------------------

CREATE TABLE dbo.Roles (
    RoleId         INT IDENTITY(1,1) NOT NULL,
    RoleName       NVARCHAR(50) NOT NULL,  -- SuperAdmin, DistrictAdmin, Principal, Teacher
    Description    NVARCHAR(200) NULL,
    IsActive       BIT NOT NULL DEFAULT 1,
    CreatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt      DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy      NVARCHAR(50) NULL,
    UpdatedBy      NVARCHAR(50) NULL,
    CONSTRAINT PK_Roles PRIMARY KEY (RoleId),
    CONSTRAINT UQ_Roles_Name UNIQUE (RoleName)
);

CREATE TABLE dbo.Users (
    UserId             INT IDENTITY(1,1) NOT NULL,
    Email              NVARCHAR(256) NOT NULL,
    Password           NVARCHAR(255) NULL,
    DisplayName        NVARCHAR(200) NULL,
    FirstName          NVARCHAR(100) NULL,
    LastName           NVARCHAR(100) NULL,
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    CONSTRAINT PK_Users PRIMARY KEY (UserId),
    CONSTRAINT UQ_Users_Email UNIQUE (Email)
);

-- One-time tokens for forgot-password flow (hashed; plain token sent by email only)
CREATE TABLE dbo.PasswordResetTokens (
    PasswordResetTokenId INT IDENTITY(1,1) NOT NULL,
    UserId               INT NOT NULL,
    TokenHash            NVARCHAR(64) NOT NULL,
    ExpiresAt            DATETIME2 NOT NULL,
    UsedAt               DATETIME2 NULL,
    CreatedAt            DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_PasswordResetTokens PRIMARY KEY (PasswordResetTokenId),
    CONSTRAINT FK_PRT_User FOREIGN KEY (UserId) REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
    CONSTRAINT UQ_PRT_TokenHash UNIQUE (TokenHash)
);
CREATE INDEX IX_PasswordResetTokens_UserId ON dbo.PasswordResetTokens(UserId);

-- -----------------------------------------------------------------------------
-- 2b. GROWTH SHEET UPLOAD (metadata; referenced by Students/Teachers for rollback)
-- -----------------------------------------------------------------------------
-- One row per uploaded growth sheet (quarter + academic year + district). Multiple uploads allowed per same district/year/quarter.
CREATE TABLE dbo.GrowthSheetUploads (
    GrowthSheetUploadId   INT IDENTITY(1,1) NOT NULL,
    DistrictId            INT NOT NULL,
    AcademicYearId        INT NOT NULL,
    QuarterCode           NVARCHAR(20) NOT NULL,
    FileName              NVARCHAR(500) NULL,
    UploadedAt            DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt            DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy            NVARCHAR(50) NULL,
    RecordCount              INT NULL,
    SkippedCount             INT NULL,
    UpdatedCount             INT NULL,
    InsertedCount             INT NULL,
    Status                NVARCHAR(20) NOT NULL DEFAULT N'Completed', -- Completed, Failed, Partial
    ErrorMessage          NVARCHAR(MAX) NULL,
    CONSTRAINT PK_GrowthSheetUploads PRIMARY KEY (GrowthSheetUploadId),
    CONSTRAINT FK_GSU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_GSU_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode)
);

-- -----------------------------------------------------------------------------
-- 3. TEACHERS & STUDENTS
-- -----------------------------------------------------------------------------

-- Teachers (from growth sheet + admin; same teacher can teach multiple grades/subjects at same campus)
CREATE TABLE dbo.Teachers (
    TeacherId          INT IDENTITY(1,1) NOT NULL,
    TeacherIdExternal  NVARCHAR(50) NOT NULL,   -- E19189, E15819 (from sheet)
    FirstName          NVARCHAR(100) NOT NULL,
    LastName           NVARCHAR(100) NOT NULL,
    DisplayName        AS (LastName + N', ' + FirstName) PERSISTED,
    IsActive           BIT NOT NULL DEFAULT 1,
    CreatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy          NVARCHAR(50) NULL,
    UpdatedBy          NVARCHAR(50) NULL,
    GrowthSheetUploadId INT NULL,  -- which growth upload first created this teacher (for rollback)
    CONSTRAINT PK_Teachers PRIMARY KEY (TeacherId),
    CONSTRAINT UQ_Teachers_External UNIQUE (TeacherIdExternal),
    CONSTRAINT FK_Teachers_GrowthSheetUpload FOREIGN KEY (GrowthSheetUploadId) REFERENCES dbo.GrowthSheetUploads(GrowthSheetUploadId)
);

-- User role assignments: one row per user + role + scope (district/campus/teacher)
-- SuperAdmin: DistrictId, CampusId, TeacherId all NULL; stateId required
-- DistrictAdmin: DistrictId + stateId set, CampusId NULL
-- Principal: DistrictId + CampusId + stateId set
-- Teacher: TeacherId set; stateId required (derived from districtId when provided)
CREATE TABLE dbo.UserRoleAssignments (
    UserRoleAssignmentId   INT IDENTITY(1,1) NOT NULL,
    UserId                 INT NOT NULL,
    RoleId                 INT NOT NULL,
    RoleDescription        NVARCHAR(200) NULL,
    stateId                INT NOT NULL,
    DistrictId             INT NULL,
    CampusId               INT NULL,
    TeacherId              INT NULL,
    DistrictIdKey           AS ISNULL(DistrictId, -1) PERSISTED,
    CampusIdKey            AS ISNULL(CampusId, -1) PERSISTED,
    TeacherIdKey           AS ISNULL(TeacherId, -1) PERSISTED,
    IsActive               BIT NOT NULL DEFAULT 1,
    TTESSAccess            BIT NOT NULL DEFAULT 1,
    CreatedAt              DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt              DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy              NVARCHAR(50) NULL,
    UpdatedBy              NVARCHAR(50) NULL,
    CONSTRAINT PK_UserRoleAssignments PRIMARY KEY (UserRoleAssignmentId),
    CONSTRAINT FK_URA_User     FOREIGN KEY (UserId)     REFERENCES dbo.Users(UserId),
    CONSTRAINT FK_URA_Role     FOREIGN KEY (RoleId)     REFERENCES dbo.Roles(RoleId),
    CONSTRAINT FK_URA_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_URA_Campus   FOREIGN KEY (CampusId)   REFERENCES dbo.Campuses(CampusId),
    CONSTRAINT FK_URA_Teacher  FOREIGN KEY (TeacherId)  REFERENCES dbo.Teachers(TeacherId),
    CONSTRAINT UQ_UserRoleAssignment UNIQUE (UserId, RoleId, DistrictIdKey, CampusIdKey, TeacherIdKey)
);

-- Teacher assignment to Campus + Grade + Subject (same teacher, multiple grades/subjects at same campus)
CREATE TABLE dbo.TeacherCampusAssignments (
    TeacherCampusAssignmentId   INT IDENTITY(1,1) NOT NULL,
    TeacherId                  INT NOT NULL,
    CampusId                   INT NOT NULL,
    GradeId                    INT NOT NULL,
    SubjectId                  INT NOT NULL,
    AcademicYearId             INT NOT NULL,
    IsActive                   BIT NOT NULL DEFAULT 1,
    CreatedAt                  DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                  DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy                  NVARCHAR(50) NULL,
    UpdatedBy                  NVARCHAR(50) NULL,
    CONSTRAINT PK_TeacherCampusAssignments PRIMARY KEY (TeacherCampusAssignmentId),
    CONSTRAINT FK_TCA_Teacher FOREIGN KEY (TeacherId) REFERENCES dbo.Teachers(TeacherId),
    CONSTRAINT FK_TCA_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses(CampusId),
    CONSTRAINT FK_TCA_Grade FOREIGN KEY (GradeId) REFERENCES dbo.Grades(GradeId),
    CONSTRAINT FK_TCA_Subject FOREIGN KEY (SubjectId) REFERENCES dbo.Subjects(SubjectId),
    CONSTRAINT FK_TCA_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT UQ_TCA UNIQUE (TeacherId, CampusId, GradeId, SubjectId, AcademicYearId)
);

-- Students (from growth sheet + admin). CampusId/GradeId = current enrollment (for matching uploads and UI).
-- Historical campus/grade per quarter is stored on StudentGrowthRecords (campus and grade can change by quarter/year).
CREATE TABLE dbo.Students (
    StudentId         INT IDENTITY(1,1) NOT NULL,
    LocalId           NVARCHAR(50) NOT NULL,   -- District/sheet Local ID (85060, 85230, etc.)
    FirstName         NVARCHAR(100) NOT NULL,
    LastName          NVARCHAR(100) NOT NULL,
    DisplayName       AS (LastName + N', ' + FirstName) PERSISTED,
    CampusId          INT NOT NULL,            -- Current campus (for matching; may update when student moves)
    GradeId           INT NOT NULL,            -- Current grade (for matching; update each academic year)
    -- Demographics (from sheet, can be updated over time)
    SpecialEdIndicator     BIT NULL,
    EconomicDisadvantage   BIT NULL,
    EmergentBilingual     NVARCHAR(100) NULL,
    Ethnicity             NVARCHAR(100) NULL,
    IsActive          BIT NOT NULL DEFAULT 1,
    CreatedAt         DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt         DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy         NVARCHAR(50) NULL,
    UpdatedBy         NVARCHAR(50) NULL,
    GrowthSheetUploadId INT NULL,  -- which growth upload first created this student (for rollback)
    CONSTRAINT PK_Students PRIMARY KEY (StudentId),
    CONSTRAINT FK_Students_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses(CampusId),
    CONSTRAINT FK_Students_Grade FOREIGN KEY (GradeId) REFERENCES dbo.Grades(GradeId),
    CONSTRAINT FK_Students_GrowthSheetUpload FOREIGN KEY (GrowthSheetUploadId) REFERENCES dbo.GrowthSheetUploads(GrowthSheetUploadId)
);

-- Unique student per campus (same LocalId could exist in different districts/campuses)
CREATE UNIQUE INDEX UQ_Students_Campus_LocalId ON dbo.Students (CampusId, LocalId);

-- -----------------------------------------------------------------------------
-- 4. STUDENT GROWTH RECORDS (per upload/quarter)
-- -----------------------------------------------------------------------------
-- Student growth-specific record per quarter (one row per student per subject per quarter per year).
-- CampusCode, GradeCode, SubjectCode store sheet values as-is (RE, ME / K, PRE-K, 2 / MATH, RLA).
-- Students table keeps CampusId/GradeId as current enrollment for matching and UI.
CREATE TABLE dbo.StudentGrowthRecords (
    StudentGrowthRecordId   INT IDENTITY(1,1) NOT NULL,
    GrowthSheetUploadId     INT NOT NULL,
    AcademicYearId         INT NOT NULL,
    QuarterCode             NVARCHAR(20) NOT NULL,
    LocalId                 NVARCHAR(50) NOT NULL,
    DistrictId              INT NOT NULL,
    CampusCode              NVARCHAR(50) NOT NULL,   -- from sheet as-is (e.g. RE, ME)
    GradeCode               NVARCHAR(50) NOT NULL,   -- from sheet as-is (e.g. K, PRE-K, 2)
    SubjectCode             NVARCHAR(50) NOT NULL,   -- from sheet as-is (e.g. MATH, RLA)
    TeacherId               NVARCHAR(50) NOT NULL,   -- sheet Instructor ID (e.g. E19189); not dbo.Teachers.TeacherId
    TestLang                NVARCHAR(50) NULL,
    -- Assessment / growth metrics: STAAR, QuarterScore, CS from sheet as proportion (e.g. 0.3846); stored as percentage (38.46) = value * 100
    STAAR                   DECIMAL(10,4) NULL,
    STAARPerLevel           TINYINT NULL,
    QuarterScore            DECIMAL(10,4) NULL,
    QuarterPerLevel         TINYINT NULL,
    Delta                   INT NULL,
    Growth                  DECIMAL(10,4) NULL,
    HB1416                  DECIMAL(10,4) NULL,
    HB1416Delta             DECIMAL(10,4) NULL,
    TotalGrowthForQuarter   DECIMAL(10,4) NULL,
    App                     TINYINT NULL,
    Meets                   TINYINT NULL,
    Masters                 TINYINT NULL,
    CS                      DECIMAL(10,4) NULL,      -- sheet proportion * 100 → percentage
    CreatedAt               DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt               DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy               NVARCHAR(50) NULL,
    UpdatedBy               NVARCHAR(50) NULL,
    CONSTRAINT PK_StudentGrowthRecords PRIMARY KEY (StudentGrowthRecordId),
    CONSTRAINT FK_SGR_Upload FOREIGN KEY (GrowthSheetUploadId) REFERENCES dbo.GrowthSheetUploads(GrowthSheetUploadId),
    CONSTRAINT FK_SGR_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_SGR_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_SGR_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode),
    CONSTRAINT UQ_StudentGrowthRecords_NaturalKey UNIQUE (DistrictId, AcademicYearId, QuarterCode, LocalId, CampusCode, GradeCode, SubjectCode, TeacherId, TestLang)
);

-- Allow same student+subject with different TestLang (e.g. English and Spanish); unique is (DistrictId, AcademicYearId, QuarterCode, LocalId, CampusCode, GradeCode, SubjectCode, TeacherId, TestLang) above.
-- VERIFIED: Class/teacher–student association can change by quarter. TeacherId (sheet Instructor ID) is stored per row (per upload).
-- Q1: (Upload_Q1, Student A, RLA, Teacher X), (Upload_Q1, Student B, RLA, Teacher X), (Upload_Q1, Student C, RLA, Teacher Y).
-- Q2: (Upload_Q2, Student A, RLA, Teacher Z), (Upload_Q2, Student C, RLA, Teacher Z). Query by GrowthSheetUploadId to get correct association per quarter.

-- -----------------------------------------------------------------------------
-- 4b. RAWSCORES (Rule 2 — used to calculate STAAR Per Level, Quarter Per Level)
--     One sheet per academic year; columns from Rawscores-2025.csv
-- -----------------------------------------------------------------------------

-- Tracks each Rawscores file upload (one per academic year; new upload replaces prior for that year)
CREATE TABLE dbo.RawscoresUploads (
    RawscoresUploadId   INT IDENTITY(1,1) NOT NULL,
    DistrictId          INT NOT NULL,
    AcademicYearId      INT NOT NULL,
    FileName            NVARCHAR(500) NULL,
    UploadedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy          NVARCHAR(50) NULL,
    RecordCount            INT NULL,
    SkippedRowCount        INT NULL,
    UpdatedRowCount        INT NULL,
    Status                NVARCHAR(20) NOT NULL DEFAULT N'Completed', -- Completed, Failed, Partial
    ErrorMessage          NVARCHAR(MAX) NULL,
    CONSTRAINT PK_RawscoresUploads PRIMARY KEY (RawscoresUploadId),
    CONSTRAINT FK_RSU_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_RSU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId)
);

-- One row per Subject + Grade + TestLang per academic year (cut scores for STAAR and Quarter level lookup)
-- Base columns = STAAR thresholds; *Latest columns = Quarter thresholds (used for Quarter Per Level)
CREATE TABLE dbo.Rawscores (
    RawscoresId             INT IDENTITY(1,1) NOT NULL,
    RawscoresUploadId       INT NOT NULL,
    SubjectCode             NVARCHAR(20) NOT NULL,   -- matches dbo.Subjects.SubjectCode (sheet codes e.g. RLA, MATH)
    GradeCode               NVARCHAR(10) NOT NULL,  -- matches dbo.Grades.GradeCode (e.g. K, 3, 12)
    TestLang                NVARCHAR(50) NOT NULL,   -- English, Spanish (from "Test Lang" in sheet)
    -- STAAR cut scores (base)
    HighNotMeetGL           TINYINT NULL,
    ApproachGL              TINYINT NULL,            -- sheet: "Approch GL"
    HighApproachGL          TINYINT NULL,            -- sheet: "High Approch GL"
    MeetGL                  TINYINT NULL,
    MasterGL                TINYINT NULL,
    -- Quarter cut scores (sheet: * Latest)
    HighNotMeetGLLatest     TINYINT NULL,
    ApproachGLLatest        TINYINT NULL,
    HighApproachGLLatest    TINYINT NULL,
    MeetGLLatest            TINYINT NULL,
    MasterGLLatest          TINYINT NULL,
    CreatedAt               DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt               DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy               NVARCHAR(50) NULL,
    UpdatedBy               NVARCHAR(50) NULL,
    CONSTRAINT PK_Rawscores PRIMARY KEY (RawscoresId),
    CONSTRAINT FK_Raw_RawscoresUpload FOREIGN KEY (RawscoresUploadId) REFERENCES dbo.RawscoresUploads(RawscoresUploadId),
    CONSTRAINT FK_Raw_Subject FOREIGN KEY (SubjectCode) REFERENCES dbo.Subjects(SubjectCode),
    CONSTRAINT FK_Raw_Grade FOREIGN KEY (GradeCode) REFERENCES dbo.Grades(GradeCode),
    CONSTRAINT UQ_Rawscores UNIQUE (RawscoresUploadId, SubjectCode, GradeCode, TestLang)
);

-- -----------------------------------------------------------------------------
-- 4c. CCMR (Rules 3 & 4 — College, Career, and Military Readiness)
--     One Excel file per upload; workbook contains one tab per month (separate stats each month).
--     Two tables only: CCMRSheetUploads (file metadata) + CCMRRecords (one row per student per month).
-- Upload inserts a row only when sheet LocalId exists in dbo.Students for the district and student grade is 9+ (Grades.SortOrder); unmatched rows are skipped (SkippedCount).
-- -----------------------------------------------------------------------------

-- One row per CCMR file upload (AcademicYearId = which school year the file belongs to)
CREATE TABLE dbo.CCMRSheetUploads (
    CCMRSheetUploadId   INT IDENTITY(1,1) NOT NULL,
    DistrictId          INT NOT NULL,
    AcademicYearId      INT NOT NULL,
    FileName            NVARCHAR(500) NULL,
    UploadedAt          DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt           DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy          NVARCHAR(50) NULL,
    RecordCount         INT NULL,
    SkippedCount        INT NULL,
    InsertedCount       INT NULL,
    UpdatedCount        INT NULL,
    Status              NVARCHAR(30) NOT NULL DEFAULT N'Staged',  -- Staged, Processing, Completed, Failed
    ErrorMessage        NVARCHAR(MAX) NULL,
    CONSTRAINT PK_CCMRSheetUploads PRIMARY KEY (CCMRSheetUploadId),
    CONSTRAINT FK_CCMRSU_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_CCMRSU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId)
);

-- One row per student per month tab (identity + monthly stats: Credits, CCMRMET, PlanA, PlanB).
-- No StudentId column: insert only when LocalId is found in dbo.Students for the district with grade >= 9.
CREATE TABLE dbo.CCMRRecords (
    CCMRRecordId        INT IDENTITY(1,1) NOT NULL,
    CCMRSheetUploadId   INT NOT NULL,
    DistrictId          INT NOT NULL,
    AcademicYearId      INT NOT NULL,
    CalendarMonth       NVARCHAR(50) NOT NULL,      -- Excel tab / month label (e.g. January)
    LocalId             NVARCHAR(50) NOT NULL,      -- from sheet "Local ID"; must exist in dbo.Students (grade 9+)
    FirstName           NVARCHAR(100) NULL,
    LastName            NVARCHAR(100) NULL,
    DateEntered         DATE NULL,                  -- from sheet "Date Entered 9th"
    AcademyCode         NVARCHAR(20) NULL,          -- FK to DistrictAcademies when present on sheet
    Credits             DECIMAL(5,2) NULL,
    CCMRMET             BIT NULL,                   -- Y/N from "CCMR MET"
    PlanA               NVARCHAR(200) NULL,
    PlanB               NVARCHAR(200) NULL,
    CreatedAt           DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt           DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy           NVARCHAR(50) NULL,
    UpdatedBy           NVARCHAR(50) NULL,
    CONSTRAINT PK_CCMRRecords PRIMARY KEY (CCMRRecordId),
    CONSTRAINT FK_CCMRR_Upload FOREIGN KEY (CCMRSheetUploadId) REFERENCES dbo.CCMRSheetUploads(CCMRSheetUploadId) ON DELETE CASCADE,
    CONSTRAINT FK_CCMRR_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_CCMRR_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_CCMRR_Academy FOREIGN KEY (DistrictId, AcademyCode) REFERENCES dbo.DistrictAcademies(DistrictId, AcademyCode),
    CONSTRAINT UQ_CCMRRecords_DistrictYearMonthStudent UNIQUE (
        DistrictId, AcademicYearId, LocalId, CalendarMonth)
);

-- -----------------------------------------------------------------------------
-- 4d. CAMPUS DAILY ATTENDANCE (Rule 5 — All Campuses daily Attendance)
--     One Excel file per upload (weekly); multiple spreadsheets (tabs) named by campus code.
--     Each tab = one campus, rows = daily attendance (Date, ADA %, Enrollment, Absent counts, etc.).
-- -----------------------------------------------------------------------------

-- One row per attendance file upload (uploaded weekly against district)
CREATE TABLE dbo.CampusAttendanceUploads (
    CampusAttendanceUploadId INT IDENTITY(1,1) NOT NULL,
    DistrictId              INT NOT NULL,
    AcademicYearId          INT NULL,             -- optional; upload may span a week
    FileName                NVARCHAR(500) NULL,
    UploadedAt              DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy              NVARCHAR(50) NULL,
    DistrictGoal            DECIMAL(5,2) NULL,        -- API districtGoal (0–100, percent) used for AbsGoal on import
    EstimatedDollarsPerStudent DECIMAL(12,2) NULL,    -- API value used for EstimatedMissed = AbsentCount × rate
    RecordCount                INT NULL,
    Status                  NVARCHAR(30) NOT NULL DEFAULT N'Staged',
    ErrorMessage            NVARCHAR(MAX) NULL,
    CONSTRAINT PK_CampusAttendanceUploads PRIMARY KEY (CampusAttendanceUploadId),
    CONSTRAINT FK_CAU_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_CAU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT UQ_CampusAttendanceUploads_Id_District UNIQUE (CampusAttendanceUploadId, DistrictId)
);

-- One row per campus code per date within an upload (DistrictId + optional AcademicYearId + CampusCode; year FK only, not composite to upload)
CREATE TABLE dbo.CampusDailyAttendance (
    CampusDailyAttendanceId  INT IDENTITY(1,1) NOT NULL,
    CampusAttendanceUploadId INT NOT NULL,
    DistrictId               INT NOT NULL,                 -- copy of upload district; aligns row with Campuses for FK
    AcademicYearId           INT NULL,                     -- copy of upload academic year (optional on upload and here)
    CampusCode               NVARCHAR(50) NOT NULL,       -- from sheet tab / campus code (as stored)
    AttendanceDate           DATE NOT NULL,
    DayOfWeek                NVARCHAR(20) NULL,   -- Monday, Tuesday, ...
    CampusADA                DECIMAL(5,2) NULL,   -- e.g. 92.80 (from "Campus ADA %")
    Enrollment               INT NULL,
    AbsentCount              INT NULL,            -- "# Students Absent"
    EstimatedMissed          DECIMAL(12,2) NULL,   -- from "Estimated $ Missed"
    AbsGoal                  INT NULL,             -- "DISTRICTS # ABS GOAL"
    StudentsAbsent           INT NULL,             -- "no. of students absent" (variance from goal)
    CreatedAt                DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy                NVARCHAR(50) NULL,
    UpdatedBy                NVARCHAR(50) NULL,
    CONSTRAINT PK_CampusDailyAttendance PRIMARY KEY (CampusDailyAttendanceId),
    CONSTRAINT FK_CDA_Upload_District FOREIGN KEY (CampusAttendanceUploadId, DistrictId) REFERENCES dbo.CampusAttendanceUploads(CampusAttendanceUploadId, DistrictId) ON DELETE CASCADE,
    CONSTRAINT FK_CDA_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_CDA_Campus FOREIGN KEY (DistrictId, CampusCode) REFERENCES dbo.Campuses(DistrictId, CampusCode),
    CONSTRAINT UQ_CampusDailyAttendance UNIQUE (CampusAttendanceUploadId, CampusCode, AttendanceDate)
);

-- -----------------------------------------------------------------------------
-- 4e. INDIVIDUAL ATTENDANCE (Rule — Individual Attendance Sheet)
--     One sheet per upload; rows = one per student.
--     Sheet: Local ID, First Name, Last Name, Middle Name, Total Days Absent, Total Days Membership.
--     Total PIA on the sheet is not imported; TotalPIA is computed as
--       ((TotalDaysMembership - TotalDaysAbsent) / TotalDaysMembership) * 100
--     Scale: ~40K+ rows per district per quarter (one row per student); 4–6 quarters per district.
-- -----------------------------------------------------------------------------

-- One row per individual attendance file upload (typically per quarter, e.g. Q2)
CREATE TABLE dbo.IndividualAttendanceUploads (
    IndividualAttendanceUploadId INT IDENTITY(1,1) NOT NULL,
    DistrictId                   INT NOT NULL,
    AcademicYearId               INT NOT NULL,
    QuarterCode                  NVARCHAR(20) NOT NULL,    -- e.g. BOY, MOY
    FileName                     NVARCHAR(500) NULL,
    UploadedAt                   DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy                   NVARCHAR(50) NULL,
    RecordCount                  INT NULL,   -- total data rows read from the sheet (sheet row count)
    SkippedCount                 INT NULL,   -- rows not persisted (blank Local ID, duplicate Local ID, no student match)
    UpdatedCount                 INT NULL,   -- rows updated in IndividualAttendanceRecords (0 for insert-only upload flow)
    InsertedCount                INT NULL,   -- rows inserted into IndividualAttendanceRecords for this upload
    Status                       NVARCHAR(30) NOT NULL DEFAULT N'Staged',
    ErrorMessage                 NVARCHAR(MAX) NULL,
    CONSTRAINT PK_IndividualAttendanceUploads PRIMARY KEY (IndividualAttendanceUploadId),
    CONSTRAINT FK_IAU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_IAU_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode)
);

-- One row per student per upload (individual attendance detail from sheet)
-- Upgrade from UQ (IndividualAttendanceUploadId, LocalId): dedupe by (DistrictId, AcademicYearId, QuarterCode, LocalId), then:
--   ALTER TABLE dbo.IndividualAttendanceRecords DROP CONSTRAINT UQ_IndividualAttendanceRecords;
--   ALTER TABLE dbo.IndividualAttendanceRecords ADD CONSTRAINT UQ_IndividualAttendanceRecords_DistrictYearQuarterLocal
--       UNIQUE (DistrictId, AcademicYearId, QuarterCode, LocalId);
CREATE TABLE dbo.IndividualAttendanceRecords (
    IndividualAttendanceRecordId INT IDENTITY(1,1) NOT NULL,
    IndividualAttendanceUploadId INT NOT NULL,
    DistrictId                   INT NOT NULL,     -- denormalized from upload for queries / joins
    AcademicYearId               INT NOT NULL,
    QuarterCode                  NVARCHAR(20) NOT NULL,
    StudentId                   INT NULL,         -- set when matched to dbo.Students (LocalId + Campus)
    LocalId                     NVARCHAR(50) NOT NULL,
    FirstName                   NVARCHAR(100) NULL,
    LastName                    NVARCHAR(100) NULL,
    MiddleName                  NVARCHAR(100) NULL,
    TotalDaysMembership         INT NULL,         -- sheet "Total Days Membership"
    TotalDaysAbsent             INT NULL,         -- sheet "Total Days Absent"
    TotalPIA                    DECIMAL(5,2) NULL, -- computed %; not from sheet
    CreatedAt                   DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                   DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy                   NVARCHAR(50) NULL,
    UpdatedBy                   NVARCHAR(50) NULL,
    CONSTRAINT PK_IndividualAttendanceRecords PRIMARY KEY (IndividualAttendanceRecordId),
    CONSTRAINT FK_IAR_Upload FOREIGN KEY (IndividualAttendanceUploadId) REFERENCES dbo.IndividualAttendanceUploads(IndividualAttendanceUploadId) ON DELETE CASCADE,
    CONSTRAINT FK_IAR_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_IAR_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_IAR_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode),
    CONSTRAINT FK_IAR_Student FOREIGN KEY (StudentId) REFERENCES dbo.Students(StudentId),
    CONSTRAINT UQ_IndividualAttendanceRecords_DistrictYearQuarterLocal
        UNIQUE (DistrictId, AcademicYearId, QuarterCode, LocalId)
);

-- -----------------------------------------------------------------------------
-- 4f. TEACHER ASSESSMENT / T-TESS (Rule 7 — Teacher Assessment)
--     Sheet of teacher evaluation scores; maps teacher to campus, grade, subject; one sheet row per evaluation.
--     Sheet columns (typical): Evaluation Id, Teacher First/Last Name, Teacher Id, Subject, Grade Level, Evaluation Date,
--     Appraiser First/Last Name, Appraiser Title, Campus, Walkthrough 1–3 Score, Observation 1–2 Score, Summative Score, Average Score.
-- -----------------------------------------------------------------------------

-- One row per teacher assessment (T-TESS) file upload
CREATE TABLE dbo.TeacherAssessmentUploads (
    TeacherAssessmentUploadId INT IDENTITY(1,1) NOT NULL,
    DistrictId                INT NOT NULL,
    AcademicYearId            INT NULL,           -- optional; e.g. from filename Dec = month
    FileName                  NVARCHAR(500) NULL,
    UploadedAt                DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy                NVARCHAR(50) NULL,
    ScoreMultiplier           DECIMAL(10,4) NULL,     -- API multiplier applied to walkthrough/observation scores (default 20)
    RecordCount               INT NULL,   -- total data rows read from the sheet (parsed rows with Evaluation Id + Teacher Id)
    SkippedCount              INT NULL,   -- sheet rows not processed as their own insert (validation skips + in-file duplicate keys where last row wins)
    UpdatedCount              INT NULL,   -- rows updated in TeacherAssessmentRecords (0 for insert-only upload flow)
    InsertedCount             INT NULL,   -- rows inserted into TeacherAssessmentRecords for this upload
    Status                    NVARCHAR(30) NOT NULL DEFAULT N'Staged',
    ErrorMessage              NVARCHAR(MAX) NULL,  -- NULL if none skipped; else JSON: skippedCount, skipped[] (reasons; superseded_by_later_row includes teacherId, subject, grade, campus)
    CONSTRAINT PK_TeacherAssessmentUploads PRIMARY KEY (TeacherAssessmentUploadId),
    CONSTRAINT FK_TAU_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_TAU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId)
);

-- One row per evaluation record (teacher + campus + grade + subject + scores).
-- Business-key uniqueness (district scope): TeacherIdExternal + CampusCode + Subjects + Grade + AcademicYearId (year nullable — NULL participates in key).
CREATE TABLE dbo.TeacherAssessmentRecords (
    TeacherAssessmentRecordId INT IDENTITY(1,1) NOT NULL,
    TeacherAssessmentUploadId INT NOT NULL,
    DistrictId                INT NOT NULL,               -- denormalized from TeacherAssessmentUploads (same as upload row)
    AcademicYearId            INT NULL,                   -- denormalized from TeacherAssessmentUploads; optional like upload
    EvaluationId              NVARCHAR(50) NOT NULL,    -- sheet "Evaluation Id" (sheet row identifier; not part of business-key unique constraint)
    TeacherIdExternal         NVARCHAR(50) NOT NULL,    -- sheet "Teacher Id" as text (e.g. E18466); not dbo.Teachers.TeacherId
    TeacherFirstName          NVARCHAR(100) NULL,       -- sheet "Teacher First Name"
    TeacherLastName           NVARCHAR(100) NULL,       -- sheet "Teacher Last Name"
    Subjects                  NVARCHAR(100) NULL,       -- sheet "Subject" as text (not FK to dbo.Subjects)
    Grade                     NVARCHAR(50) NULL,       -- sheet "Grade Level"
    EvaluationDate            DATE NULL,                -- sheet "Evaluation Date"
    AppraiserFirstName        NVARCHAR(100) NULL,      -- sheet "Appraiser First Name"
    AppraiserLastName         NVARCHAR(100) NULL,      -- sheet "Appraiser Last Name"
    AppraiserTitle            NVARCHAR(100) NULL,      -- sheet "Appraiser Title" (e.g. Principal)
    CampusCode                NVARCHAR(50) NULL,       -- sheet "Campus" (matches dbo.Campuses.CampusCode within upload district when resolved)
    Walkthrough1Score         DECIMAL(5,2) NULL,       -- sheet "Walkthrough 1 Score"
    Walkthrough2Score         DECIMAL(5,2) NULL,       -- sheet "Walkthrough 2 Score"
    Walkthrough3Score         DECIMAL(5,2) NULL,       -- sheet "Walkthrough 3 Score"
    Observation1Score         DECIMAL(5,2) NULL,       -- sheet "Observation 1 Score" (formerly Walkthrough 4)
    Observation2Score         DECIMAL(5,2) NULL,       -- sheet "Observation 2 Score" (formerly Observation 1)
    SummativeScore            DECIMAL(5,2) NULL,       -- sheet "Summative Score" (formerly Observation 2)
    AverageScore              DECIMAL(5,2) NULL,       -- computed average (formerly Summative Score)
    CreatedAt                 DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                 DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy                 NVARCHAR(50) NULL,
    UpdatedBy                 NVARCHAR(50) NULL,
    CONSTRAINT PK_TeacherAssessmentRecords PRIMARY KEY (TeacherAssessmentRecordId),
    CONSTRAINT FK_TAR_Upload FOREIGN KEY (TeacherAssessmentUploadId) REFERENCES dbo.TeacherAssessmentUploads(TeacherAssessmentUploadId) ON DELETE CASCADE,
    CONSTRAINT FK_TAR_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_TAR_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT UQ_TAR_District_Year_Teacher_Campus_Subjects_Grade UNIQUE (
        DistrictId, AcademicYearId, TeacherIdExternal, CampusCode, Subjects, Grade)
);

-- -----------------------------------------------------------------------------
-- 4g. STUDENT STANDARDS (Rule 8 — reference: 5G Quarter 1 (2025-2026) Standards.csv)
--     Sheet fields: LocalId, GradeCode, SubjectCode + dynamic standard columns (e.g. 5.1.A [P]) and values (e.g. 50%).
--     Three tables: upload metadata, column catalog per upload/grade/subject, one row per student with JSON scores.
--     StandardsJson: {"5.1.A [P]": 50.34, "5.1.B [P]": 67.22} — numeric decimals only; omit blank/non-numeric cells.
-- -----------------------------------------------------------------------------

CREATE TABLE dbo.StudentStandardsUploads (
    StudentStandardsUploadId INT IDENTITY(1,1) NOT NULL,
    DistrictId               INT NOT NULL,
    AcademicYearId           INT NOT NULL,
    QuarterCode              NVARCHAR(20) NOT NULL,    -- e.g. BOY, MOY
    FileName                 NVARCHAR(500) NULL,
    UploadedAt               DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UploadedBy               NVARCHAR(50) NULL,
    RecordCount              INT NULL,   -- total data rows read from the sheet (sheet row count)
    SkippedCount             INT NULL,   -- rows not persisted (blank LocalId, invalid grade/subject, etc.)
    UpdatedCount             INT NULL,   -- student rows updated in StudentStandardsRecords
    InsertedCount            INT NULL,   -- student rows inserted into StudentStandardsRecords for this upload
    Status                   NVARCHAR(30) NOT NULL DEFAULT N'Staged',
    ErrorMessage             NVARCHAR(MAX) NULL,
    CONSTRAINT PK_StudentStandardsUploads PRIMARY KEY (StudentStandardsUploadId),
    CONSTRAINT FK_SSU_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_SSU_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode)
);

CREATE TABLE dbo.StudentStandardsColumns (
    StudentStandardsColumnId   INT IDENTITY(1,1) NOT NULL,
    StudentStandardsUploadId   INT NOT NULL,
    DistrictId                 INT NOT NULL,
    AcademicYearId             INT NOT NULL,
    QuarterCode                NVARCHAR(20) NOT NULL,
    GradeCode                  NVARCHAR(50) NOT NULL,
    SubjectCode                NVARCHAR(50) NOT NULL,
    StandardCode               NVARCHAR(100) NOT NULL,
    SortOrder                  SMALLINT NOT NULL DEFAULT 0,
    ColumnIndex                SMALLINT NULL,
    CreatedAt                  DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                  DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_StudentStandardsColumns PRIMARY KEY (StudentStandardsColumnId),
    CONSTRAINT FK_SSC_Upload FOREIGN KEY (StudentStandardsUploadId) REFERENCES dbo.StudentStandardsUploads(StudentStandardsUploadId),
    CONSTRAINT FK_SSC_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_SSC_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_SSC_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode),
    CONSTRAINT UQ_StudentStandardsColumns UNIQUE (
        DistrictId, AcademicYearId, QuarterCode, GradeCode, SubjectCode, StandardCode)
);

CREATE TABLE dbo.StudentStandardsRecords (
    StudentStandardsRecordId   INT IDENTITY(1,1) NOT NULL,
    StudentStandardsUploadId   INT NOT NULL,
    DistrictId                 INT NOT NULL,
    AcademicYearId             INT NOT NULL,
    QuarterCode                NVARCHAR(20) NOT NULL,
    CampusCode                 NVARCHAR(50) NOT NULL,   -- denormalized from student campus at upload
    StudentId                  INT NOT NULL,
    LocalId                    NVARCHAR(50) NOT NULL,
    GradeCode                  NVARCHAR(50) NOT NULL,   -- from sheet (e.g. 5, K)
    SubjectCode                NVARCHAR(50) NOT NULL,   -- from sheet (e.g. MATH, RLA)
    TeacherIdExternal          NVARCHAR(50) NULL,       -- from StudentGrowthRecords at upload
    StandardsJson              NVARCHAR(MAX) NOT NULL,  -- {"5.1.A [P]": 50.34, ...}
    CreatedAt                  DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    UpdatedAt                  DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
    CreatedBy                  NVARCHAR(50) NULL,
    UpdatedBy                  NVARCHAR(50) NULL,
    CONSTRAINT PK_StudentStandardsRecords PRIMARY KEY (StudentStandardsRecordId),
    CONSTRAINT CK_SSR_StandardsJson CHECK (ISJSON(StandardsJson) = 1),
    CONSTRAINT FK_SSR_Upload FOREIGN KEY (StudentStandardsUploadId) REFERENCES dbo.StudentStandardsUploads(StudentStandardsUploadId) ON DELETE CASCADE,
    CONSTRAINT FK_SSR_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts(DistrictId),
    CONSTRAINT FK_SSR_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears(AcademicYearId),
    CONSTRAINT FK_SSR_DistrictQuarter FOREIGN KEY (DistrictId, AcademicYearId, QuarterCode) REFERENCES dbo.DistrictQuarters(DistrictId, AcademicYearId, QuarterCode),
    CONSTRAINT FK_SSR_Student FOREIGN KEY (StudentId) REFERENCES dbo.Students(StudentId),
    CONSTRAINT UQ_StudentStandardsRecords UNIQUE (
        DistrictId, AcademicYearId, QuarterCode, LocalId, GradeCode, SubjectCode)
);

-- -----------------------------------------------------------------------------
-- 5. INDEXES FOR QUERYING BY ACADEMIC YEAR, QUARTER, CAMPUS, DISTRICT
-- Scale: 40K+ IndividualAttendanceRecords per district per quarter; 40K–160K+ StudentGrowthRecords
-- per district per quarter (multi-subject); 4–6 quarters per district; multiple districts.
-- -----------------------------------------------------------------------------

-- GrowthSheetUploads: list/filter by district, year, quarter (multi-district; 4–6 quarters per district)
CREATE INDEX IX_GrowthSheetUploads_District ON dbo.GrowthSheetUploads (DistrictId);
CREATE INDEX IX_GrowthSheetUploads_District_Year_Quarter ON dbo.GrowthSheetUploads (DistrictId, AcademicYearId, QuarterCode);
CREATE INDEX IX_GrowthSheetUploads_AcademicYear ON dbo.GrowthSheetUploads (AcademicYearId);
CREATE INDEX IX_GrowthSheetUploads_Quarter ON dbo.GrowthSheetUploads (QuarterCode);
-- StudentGrowthRecords: 40K+ rows per district per quarter (multi-subject); CampusCode/GradeCode/SubjectCode from sheet (NVARCHAR)
-- Upload + Campus + LocalId: mobility / metrics scoped to latest GrowthSheetUploadId (seek, then DISTINCT LocalId)
CREATE INDEX IX_StudentGrowthRecords_Upload_Campus_LocalId
    ON dbo.StudentGrowthRecords (GrowthSheetUploadId, CampusCode, LocalId);
CREATE INDEX IX_StudentGrowthRecords_District_Year_Quarter ON dbo.StudentGrowthRecords (DistrictId, AcademicYearId, QuarterCode);
CREATE INDEX IX_StudentGrowthRecords_LocalId ON dbo.StudentGrowthRecords (DistrictId, LocalId);
CREATE INDEX IX_StudentGrowthRecords_Teacher ON dbo.StudentGrowthRecords (TeacherId);
CREATE INDEX IX_Students_Campus ON dbo.Students (CampusId);
CREATE INDEX IX_Students_LocalId ON dbo.Students (LocalId);
CREATE INDEX IX_Students_GrowthSheetUploadId ON dbo.Students (GrowthSheetUploadId) WHERE GrowthSheetUploadId IS NOT NULL;
CREATE INDEX IX_Teachers_GrowthSheetUploadId ON dbo.Teachers (GrowthSheetUploadId) WHERE GrowthSheetUploadId IS NOT NULL;
CREATE INDEX IX_Campuses_District ON dbo.Campuses (DistrictId);
CREATE INDEX IX_DistrictQuarters_District_Year ON dbo.DistrictQuarters (DistrictId, AcademicYearId);
CREATE INDEX IX_DistrictSubjects_District ON dbo.DistrictSubjects (DistrictId);
CREATE INDEX IX_DistrictAcademies_District ON dbo.DistrictAcademies (DistrictId);
CREATE INDEX IX_RawscoresUploads_District ON dbo.RawscoresUploads (DistrictId);
CREATE INDEX IX_RawscoresUploads_AcademicYear ON dbo.RawscoresUploads (AcademicYearId);
CREATE INDEX IX_Rawscores_Lookup ON dbo.Rawscores (RawscoresUploadId, SubjectCode, GradeCode, TestLang);
CREATE INDEX IX_CCMRSheetUploads_District_Year_UploadedAt ON dbo.CCMRSheetUploads (DistrictId, AcademicYearId, UploadedAt DESC);
CREATE INDEX IX_CCMRSheetUploads_Status ON dbo.CCMRSheetUploads (Status);
CREATE INDEX IX_CCMRRecords_Upload ON dbo.CCMRRecords (CCMRSheetUploadId);
CREATE INDEX IX_CCMRRecords_DistrictYearMonth ON dbo.CCMRRecords (DistrictId, AcademicYearId, CalendarMonth);
CREATE INDEX IX_CCMRRecords_DistrictYearLocalId ON dbo.CCMRRecords (DistrictId, AcademicYearId, LocalId);
CREATE INDEX IX_CampusAttendanceUploads_District ON dbo.CampusAttendanceUploads (DistrictId);
CREATE INDEX IX_CampusAttendanceUploads_AcademicYear ON dbo.CampusAttendanceUploads (AcademicYearId);
CREATE INDEX IX_CampusDailyAttendance_Date ON dbo.CampusDailyAttendance (AttendanceDate);
CREATE INDEX IX_CampusDailyAttendance_DistrictYearCampusDate ON dbo.CampusDailyAttendance (DistrictId, AcademicYearId, CampusCode, AttendanceDate);
CREATE INDEX IX_IndividualAttendanceUploads_District ON dbo.IndividualAttendanceUploads (DistrictId);
CREATE INDEX IX_IndividualAttendanceUploads_Quarter ON dbo.IndividualAttendanceUploads (AcademicYearId, QuarterCode);
CREATE INDEX IX_IndividualAttendanceRecords_Upload ON dbo.IndividualAttendanceRecords (IndividualAttendanceUploadId);
CREATE INDEX IX_IndividualAttendanceRecords_DistrictYearQuarter ON dbo.IndividualAttendanceRecords (DistrictId, AcademicYearId, QuarterCode);
CREATE INDEX IX_IndividualAttendanceRecords_Student ON dbo.IndividualAttendanceRecords (StudentId);
CREATE INDEX IX_IndividualAttendanceRecords_LocalId ON dbo.IndividualAttendanceRecords (LocalId);
CREATE INDEX IX_TeacherAssessmentUploads_District ON dbo.TeacherAssessmentUploads (DistrictId);
CREATE INDEX IX_TeacherAssessmentUploads_AcademicYear ON dbo.TeacherAssessmentUploads (AcademicYearId);
CREATE INDEX IX_TeacherAssessmentRecords_Upload ON dbo.TeacherAssessmentRecords (TeacherAssessmentUploadId);
CREATE INDEX IX_TeacherAssessmentRecords_District_AcademicYear ON dbo.TeacherAssessmentRecords (DistrictId, AcademicYearId);
CREATE INDEX IX_TeacherAssessmentRecords_EvaluationId ON dbo.TeacherAssessmentRecords (EvaluationId);
CREATE INDEX IX_TeacherAssessmentRecords_TeacherIdExternal ON dbo.TeacherAssessmentRecords (TeacherIdExternal);
CREATE INDEX IX_TeacherAssessmentRecords_CampusCode ON dbo.TeacherAssessmentRecords (CampusCode);
CREATE INDEX IX_StudentStandardsUploads_District ON dbo.StudentStandardsUploads (DistrictId);
CREATE INDEX IX_StudentStandardsUploads_Year_Quarter ON dbo.StudentStandardsUploads (DistrictId, AcademicYearId, QuarterCode);
CREATE INDEX IX_StudentStandardsColumns_Upload ON dbo.StudentStandardsColumns (StudentStandardsUploadId);
CREATE INDEX IX_StudentStandardsColumns_Scope ON dbo.StudentStandardsColumns (
    DistrictId, AcademicYearId, QuarterCode, GradeCode, SubjectCode)
    INCLUDE (StandardCode, SortOrder);
CREATE INDEX IX_StudentStandardsRecords_Upload ON dbo.StudentStandardsRecords (StudentStandardsUploadId);
CREATE INDEX IX_StudentStandardsRecords_Scope ON dbo.StudentStandardsRecords (
    DistrictId, AcademicYearId, QuarterCode, CampusCode, GradeCode, SubjectCode)
    INCLUDE (LocalId, StudentId, StandardsJson, TeacherIdExternal);
CREATE INDEX IX_StudentStandardsRecords_Student ON dbo.StudentStandardsRecords (StudentId);
CREATE INDEX IX_StudentStandardsRecords_Teacher ON dbo.StudentStandardsRecords (TeacherIdExternal)
    WHERE TeacherIdExternal IS NOT NULL;

END; -- IF OBJECT_ID(dbo.States)
-- GO

-- -----------------------------------------------------------------------------
-- 5b. Return format (one row per student — like the sheet)
--     Column list: SELECT StandardCode, SortOrder FROM dbo.StudentStandardsColumns
--       WHERE DistrictId = @d AND AcademicYearId = @y AND QuarterCode = @q
--         AND GradeCode = @grade AND SubjectCode = @subject ORDER BY SortOrder, StandardCode.
--     Scores: SELECT LocalId, StandardsJson FROM dbo.StudentStandardsRecords (same scope filters).
--     Example StandardsJson: {"5.1.A [P]": 50.34, "5.1.B [P]": 67.22}
-- -----------------------------------------------------------------------------

-- -----------------------------------------------------------------------------
-- 6. SEEDS — moved to database/seed_data.sql (run after this script)
-- -----------------------------------------------------------------------------

-- -----------------------------------------------------------------------------
-- 7. GET CURRENT QUARTER (example: how system knows quarter from date)
-- -----------------------------------------------------------------------------
-- Returns the DistrictQuarterId for the quarter that contains @AsOfDate
-- for the given district and academic year. Use QuarterCode (BOY, PA1, MOY, etc.) on frontend.
/*
CREATE FUNCTION dbo.fn_GetCurrentDistrictQuarterId (
    @DistrictId     INT,
    @AcademicYearId INT,
    @AsOfDate       DATE  -- e.g. CAST(GETUTCDATE() AS DATE)
)
RETURNS INT
AS
BEGIN
    DECLARE @StartYear SMALLINT, @EndYear SMALLINT;
    SELECT @StartYear = YEAR(StartDate), @EndYear = YEAR(EndDate)
    FROM dbo.AcademicYears WHERE AcademicYearId = @AcademicYearId;

    RETURN (
        SELECT TOP (1) dq.DistrictQuarterId
        FROM dbo.DistrictQuarters dq
        WHERE dq.DistrictId = @DistrictId
          AND dq.AcademicYearId = @AcademicYearId
          AND dq.IsActive = 1
          AND (
              (MONTH(dq.StartDate) >= 8 AND DATEFROMPARTS(@StartYear, MONTH(dq.StartDate), DAY(dq.StartDate)) <= @AsOfDate)
              OR
              (MONTH(dq.StartDate) < 8 AND DATEFROMPARTS(@EndYear, MONTH(dq.StartDate), DAY(dq.StartDate)) <= @AsOfDate)
          )
        ORDER BY
          CASE WHEN MONTH(dq.StartDate) >= 8
               THEN DATEFROMPARTS(@StartYear, MONTH(dq.StartDate), DAY(dq.StartDate))
               ELSE DATEFROMPARTS(@EndYear, MONTH(dq.StartDate), DAY(dq.StartDate))
          END DESC
    );
END;
*/
-- Usage: SELECT dbo.fn_GetCurrentDistrictQuarterId(1, 1, CAST(GETUTCDATE() AS DATE));

-- -----------------------------------------------------------------------------
-- SUMMARY
-- -----------------------------------------------------------------------------
-- AccountabilityCutPoints: A-F MinScore by District + Domain + CampusCategory (ES/MS/HS/ECA; ECA=Elem)
-- States          -> Districts -> Campuses (with CampusCategories, CampusCode, CampusIdExternal)
-- Districts       -> DistrictQuarters (quarter definitions per district per academic year)
-- Districts       -> DistrictAcademies (career academy codes per district; CCMR Academy column)
-- AcademicYears   -> used by GrowthSheetUploads, TeacherCampusAssignments, RawscoresUploads
-- GrowthSheetUploads: one per quarter per academic year (upload metadata)
-- Students        -> Campus, Grade; identified by LocalId per Campus
-- Teachers        -> TeacherCampusAssignments (Campus + Grade + Subject + AcademicYear)
-- StudentGrowthRecords: growth metrics per LocalId, Subject, Quarter (DistrictId + AcademicYearId + QuarterCode), with sheet TeacherId (association per quarter; class changes supported)
-- RawscoresUploads -> Rawscores: one upload per academic year; Rawscores = cut scores per SubjectCode/GradeCode/TestLang (STAAR + Quarter levels)
-- CCMRSheetUploads -> CCMRRecords (LocalId in Students grade 9+; CalendarMonth + Credits/CCMRMET/PlanA/PlanB)
-- CampusAttendanceUploads (Rule 5) -> CampusDailyAttendance (DistrictId, optional AcademicYearId, CampusCode per AttendanceDate within upload)
-- IndividualAttendanceUploads -> IndividualAttendanceRecords (names + TotalDaysMembership/Absent from sheet; TotalPIA computed; StudentId when matched)
-- TeacherAssessmentUploads (Rule 7 — T-TESS) -> TeacherAssessmentRecords (UQ: DistrictId + AcademicYearId + TeacherIdExternal + CampusCode + Subjects + Grade)
-- StudentStandardsUploads (Rule 8) -> StudentStandardsColumns (headers) + StudentStandardsRecords (StandardsJson per student)
-- Users           -> FirstName, LastName, DisplayName; Roles via UserRoleAssignments (stateId required per assignment)
