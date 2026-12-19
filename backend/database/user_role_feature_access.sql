/*
  Per-user feature access on role assignments.

  ClassroomObservationAccess mirrors TTESSAccess: a Principal with 0 loses the
  Classroom Observation menu item, route and API; every other role is unaffected.

  Existing rows are backfilled to 1 because Classroom Observation is currently
  available to every authenticated role - nobody gains or loses access.
  Idempotent.
*/
SET NOCOUNT ON;
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;

IF COL_LENGTH('dbo.UserRoleAssignments', 'ClassroomObservationAccess') IS NULL
BEGIN
    ALTER TABLE dbo.UserRoleAssignments
        ADD ClassroomObservationAccess BIT NOT NULL
        CONSTRAINT DF_URA_ClassroomObservationAccess DEFAULT 1;
END
GO

UPDATE dbo.UserRoleAssignments
SET ClassroomObservationAccess = 1
WHERE ClassroomObservationAccess IS NULL;

SELECT 'principals with Classroom Observation access' AS report,
       SUM(CASE WHEN a.ClassroomObservationAccess = 1 THEN 1 ELSE 0 END) AS enabled,
       COUNT(*) AS principals
FROM dbo.UserRoleAssignments a
JOIN dbo.Roles r ON r.RoleId = a.RoleId
WHERE r.RoleName = 'Principal';
