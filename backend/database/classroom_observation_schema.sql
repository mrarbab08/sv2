-- ============================================================
-- Classroom Observation feature (S-implify portal)
-- Template-driven observation instruments, observations and ratings.
-- ============================================================

IF OBJECT_ID('dbo.ObservationTemplates', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationTemplates (
    TemplateId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationTemplates PRIMARY KEY,
    TemplateKey NVARCHAR(50) NOT NULL,
    Name NVARCHAR(200) NOT NULL,
    ShortName NVARCHAR(100) NOT NULL,
    Subject NVARCHAR(50) NOT NULL,
    LessonType NVARCHAR(50) NOT NULL,
    GradesCsv NVARCHAR(200) NULL,
    Source NVARCHAR(300) NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT DF_ObsTemplates_Status DEFAULT 'active',
    Version INT NOT NULL CONSTRAINT DF_ObsTemplates_Version DEFAULT 1,
    CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_ObsTemplates_CreatedAt DEFAULT SYSUTCDATETIME(),
    UpdatedAt DATETIME2 NOT NULL CONSTRAINT DF_ObsTemplates_UpdatedAt DEFAULT SYSUTCDATETIME(),
    CreatedBy NVARCHAR(50) NULL,
    UpdatedBy NVARCHAR(50) NULL,
    CONSTRAINT UQ_ObservationTemplates_Key UNIQUE (TemplateKey)
);
END;

IF OBJECT_ID('dbo.ObservationTemplateSections', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationTemplateSections (
    SectionId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationTemplateSections PRIMARY KEY,
    TemplateId INT NOT NULL,
    SectionKey NVARCHAR(60) NOT NULL,
    DomainCode NVARCHAR(10) NOT NULL,
    Name NVARCHAR(150) NOT NULL,
    Alignment NVARCHAR(200) NULL,
    GuidingQuestion NVARCHAR(1000) NULL,
    SortOrder INT NOT NULL,
    CONSTRAINT FK_ObsTemplateSections_Template FOREIGN KEY (TemplateId) REFERENCES dbo.ObservationTemplates (TemplateId) ON DELETE CASCADE,
    CONSTRAINT UQ_ObsTemplateSections_Key UNIQUE (TemplateId, SectionKey)
);
END;

IF OBJECT_ID('dbo.ObservationTemplateQuestions', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationTemplateQuestions (
    QuestionId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationTemplateQuestions PRIMARY KEY,
    SectionId INT NOT NULL,
    QuestionKey NVARCHAR(80) NOT NULL,
    Name NVARCHAR(150) NOT NULL,
    Prompt NVARCHAR(1000) NOT NULL,
    HelpText NVARCHAR(1000) NULL,
    IsRequired BIT NOT NULL CONSTRAINT DF_ObsTemplateQuestions_Required DEFAULT 1,
    IsActive BIT NOT NULL CONSTRAINT DF_ObsTemplateQuestions_Active DEFAULT 1,
    SortOrder INT NOT NULL,
    RubricJson NVARCHAR(MAX) NULL,
    CONSTRAINT FK_ObsTemplateQuestions_Section FOREIGN KEY (SectionId) REFERENCES dbo.ObservationTemplateSections (SectionId) ON DELETE CASCADE,
    CONSTRAINT UQ_ObsTemplateQuestions_Key UNIQUE (SectionId, QuestionKey)
);
END;

IF OBJECT_ID('dbo.Observations', 'U') IS NULL
BEGIN
CREATE TABLE dbo.Observations (
    ObservationId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Observations PRIMARY KEY,
    DistrictId INT NOT NULL,
    AcademicYearId INT NOT NULL,
    QuarterCode NVARCHAR(20) NOT NULL,
    CampusId INT NULL,
    TeacherId INT NOT NULL,
    ObserverUserId INT NOT NULL,
    TemplateId INT NOT NULL,
    TemplateVersion INT NOT NULL,
    Subject NVARCHAR(50) NULL,
    GradeCode NVARCHAR(10) NULL,
    ObservationDate DATE NOT NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT DF_Observations_Status DEFAULT 'Draft',
    Notes NVARCHAR(MAX) NULL,
    Praise NVARCHAR(MAX) NULL,
    AreaOfGrowth NVARCHAR(MAX) NULL,
    NextActionStep NVARCHAR(MAX) NULL,
    PreviousActionStep NVARCHAR(MAX) NULL,
    SubmittedAt DATETIME2 NULL,
    CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_Observations_CreatedAt DEFAULT SYSUTCDATETIME(),
    UpdatedAt DATETIME2 NOT NULL CONSTRAINT DF_Observations_UpdatedAt DEFAULT SYSUTCDATETIME(),
    CreatedBy NVARCHAR(50) NULL,
    UpdatedBy NVARCHAR(50) NULL,
    CONSTRAINT FK_Observations_District FOREIGN KEY (DistrictId) REFERENCES dbo.Districts (DistrictId),
    CONSTRAINT FK_Observations_AcademicYear FOREIGN KEY (AcademicYearId) REFERENCES dbo.AcademicYears (AcademicYearId),
    CONSTRAINT FK_Observations_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId),
    CONSTRAINT FK_Observations_Teacher FOREIGN KEY (TeacherId) REFERENCES dbo.Teachers (TeacherId),
    CONSTRAINT FK_Observations_Observer FOREIGN KEY (ObserverUserId) REFERENCES dbo.Users (UserId),
    CONSTRAINT FK_Observations_Template FOREIGN KEY (TemplateId) REFERENCES dbo.ObservationTemplates (TemplateId)
);
CREATE INDEX IX_Observations_Scope ON dbo.Observations (DistrictId, AcademicYearId, QuarterCode, ObservationDate);
CREATE INDEX IX_Observations_Teacher ON dbo.Observations (TeacherId);
END;

IF OBJECT_ID('dbo.ObservationRatings', 'U') IS NULL
BEGIN
CREATE TABLE dbo.ObservationRatings (
    RatingId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_ObservationRatings PRIMARY KEY,
    ObservationId INT NOT NULL,
    QuestionId INT NOT NULL,
    DomainCode NVARCHAR(10) NOT NULL,
    IndicatorName NVARCHAR(150) NOT NULL,
    Rating INT NULL,
    Comment NVARCHAR(1000) NULL,
    CONSTRAINT FK_ObservationRatings_Observation FOREIGN KEY (ObservationId) REFERENCES dbo.Observations (ObservationId) ON DELETE CASCADE,
    CONSTRAINT FK_ObservationRatings_Question FOREIGN KEY (QuestionId) REFERENCES dbo.ObservationTemplateQuestions (QuestionId),
    CONSTRAINT UQ_ObservationRatings_Question UNIQUE (ObservationId, QuestionId)
);
CREATE INDEX IX_ObservationRatings_Question ON dbo.ObservationRatings (QuestionId);
END;
