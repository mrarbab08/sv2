-- ============================================================
-- Classroom Observation V5 additions (S-implify portal)
-- Additive only: template version history, unpublished drafts,
-- district settings, roster upload history and teacher profile
-- fields that the original Teachers table does not carry.
-- Run after classroom_observation_schema.sql.
-- ============================================================

IF OBJECT_ID('dbo.ObservationTemplateVersions', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationTemplateVersions (
    VersionId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationTemplateVersions PRIMARY KEY,
    TemplateId INT NOT NULL,
    Version INT NOT NULL,
    SnapshotJson NVARCHAR(MAX) NOT NULL,
    Note NVARCHAR(500) NULL,
    PublishedAt DATETIME2 NOT NULL CONSTRAINT DF_OTV_PublishedAt DEFAULT SYSUTCDATETIME(),
    PublishedBy NVARCHAR(100) NULL,
    CONSTRAINT FK_OTV_Template FOREIGN KEY (TemplateId) REFERENCES dbo.ObservationTemplates (TemplateId) ON DELETE CASCADE,
    CONSTRAINT UQ_OTV_TemplateVersion UNIQUE (TemplateId, Version)
);
END;

IF OBJECT_ID('dbo.ObservationTemplateDrafts', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationTemplateDrafts (
    TemplateId INT NOT NULL CONSTRAINT PK_ObservationTemplateDrafts PRIMARY KEY,
    DraftJson NVARCHAR(MAX) NOT NULL,
    UpdatedAt DATETIME2 NOT NULL CONSTRAINT DF_OTD_UpdatedAt DEFAULT SYSUTCDATETIME(),
    UpdatedBy NVARCHAR(100) NULL,
    CONSTRAINT FK_OTD_Template FOREIGN KEY (TemplateId) REFERENCES dbo.ObservationTemplates (TemplateId) ON DELETE CASCADE
);
END;

IF OBJECT_ID('dbo.ObservationSettings', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationSettings (
    DistrictId INT NOT NULL CONSTRAINT PK_ObservationSettings PRIMARY KEY,
    SettingsJson NVARCHAR(MAX) NOT NULL,
    UpdatedAt DATETIME2 NOT NULL CONSTRAINT DF_OS_UpdatedAt DEFAULT SYSUTCDATETIME(),
    UpdatedBy NVARCHAR(100) NULL,
    CONSTRAINT FK_OS_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts (DistrictId)
);
END;

IF OBJECT_ID('dbo.ObservationUploads', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationUploads (
    UploadId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationUploads PRIMARY KEY,
    DistrictId INT NOT NULL,
    FileName NVARCHAR(300) NOT NULL,
    UploadedBy NVARCHAR(100) NULL,
    UploadedAt DATETIME2 NOT NULL CONSTRAINT DF_OU_UploadedAt DEFAULT SYSUTCDATETIME(),
    AddedCount INT NOT NULL CONSTRAINT DF_OU_Added DEFAULT 0,
    UpdatedCount INT NOT NULL CONSTRAINT DF_OU_Updated DEFAULT 0,
    SkippedCount INT NOT NULL CONSTRAINT DF_OU_Skipped DEFAULT 0,
    CONSTRAINT FK_OU_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts (DistrictId)
);
END;

IF OBJECT_ID('dbo.ObservationTeacherProfiles', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationTeacherProfiles (
    TeacherId INT NOT NULL CONSTRAINT PK_ObservationTeacherProfiles PRIMARY KEY,
    InstructorId NVARCHAR(100) NULL,
    Email NVARCHAR(200) NULL,
    TeaId NVARCHAR(50) NULL,
    CampusId INT NULL,
    GradesCsv NVARCHAR(200) NULL,
    SubjectsCsv NVARCHAR(200) NULL,
    Status NVARCHAR(20) NULL,
    Source NVARCHAR(100) NULL,
    UpdatedAt DATETIME2 NOT NULL CONSTRAINT DF_OTP_UpdatedAt DEFAULT SYSUTCDATETIME(),
    UpdatedBy NVARCHAR(100) NULL,
    CONSTRAINT FK_OTP_Teacher FOREIGN KEY (TeacherId) REFERENCES dbo.Teachers (TeacherId) ON DELETE CASCADE,
    CONSTRAINT FK_OTP_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId)
);
END;

-- Additive columns introduced by the V5 prototype that must survive publishing.
IF COL_LENGTH('dbo.ObservationTeacherProfiles', 'Source') IS NULL
    ALTER TABLE dbo.ObservationTeacherProfiles ADD Source NVARCHAR(100) NULL;
IF COL_LENGTH('dbo.ObservationTemplateSections', 'IsArchived') IS NULL
    ALTER TABLE dbo.ObservationTemplateSections ADD IsArchived BIT NOT NULL CONSTRAINT DF_OTS_IsArchived DEFAULT 0;
