/*
  Per-user-role feature access for the Users List feature (and the Teacher T-TESS toggle).

  UsersAccess mirrors TTESSAccess / ClassroomObservationAccess on
  dbo.UserRoleAssignments. It is only meaningful for DistrictAdmin assignments;
  SuperAdmin keeps unrestricted access and Principal/Teacher never get Users.

  Backfill preserves current effective access - nobody silently gains or loses
  a feature:
    * DistrictAdmin assignments get UsersAccess = 1 (District Admins can open
      the Users List today).
    * Every other role gets UsersAccess = 0.
    * Teacher assignments get TTESSAccess = 0, because a Teacher is currently
      blocked from T-TESS by the role check and now has an explicit toggle.
      (Classroom Observation already defaults to 1 for every role, so it is
      preserved as-is.)

  Idempotent: the one-time block runs only when the column does not exist yet,
  so re-running never overwrites a value an administrator changed later.
*/
SET NOCOUNT ON;
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;

IF COL_LENGTH('dbo.UserRoleAssignments', 'UsersAccess') IS NULL
BEGIN
    ALTER TABLE dbo.UserRoleAssignments
        ADD UsersAccess BIT NOT NULL
        CONSTRAINT DF_URA_UsersAccess DEFAULT 1;

    -- Dynamic SQL so the statements compile after the column exists
    -- (a batch is compiled as a whole, before the ALTER takes effect).
    EXEC sp_executesql N'
        UPDATE a
        SET UsersAccess = CASE WHEN r.RoleName = ''DistrictAdmin'' THEN 1 ELSE 0 END
        FROM dbo.UserRoleAssignments a
        JOIN dbo.Roles r ON r.RoleId = a.RoleId;';

    EXEC sp_executesql N'
        UPDATE a
        SET TTESSAccess = 0
        FROM dbo.UserRoleAssignments a
        JOIN dbo.Roles r ON r.RoleId = a.RoleId
        WHERE r.RoleName = ''Teacher''
          AND a.TTESSAccess = 1;';
END
GO

SELECT 'assignments with Users access' AS report,
       SUM(CASE WHEN a.UsersAccess = 1 THEN 1 ELSE 0 END) AS enabled,
       COUNT(*) AS total
FROM dbo.UserRoleAssignments a;
