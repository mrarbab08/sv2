/*
  Rollback for the marked TEST batch TEST-CO-TEACHER5-20261214.
  Deletes ONLY the five observations created by that batch (matched by marker and exact IDs)
  and their rating rows. No other observation, teacher, year or history is touched.
*/
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;

BEGIN TRANSACTION;

DECLARE @ids TABLE (ObservationId INT PRIMARY KEY);
INSERT INTO @ids (ObservationId)
SELECT ObservationId FROM dbo.Observations
WHERE ObservationId IN (20,21,22,23,24)
  AND Notes LIKE '%TEST-CO-TEACHER5-20261214%';

DELETE r FROM dbo.ObservationRatings r JOIN @ids i ON i.ObservationId = r.ObservationId;
DELETE o FROM dbo.Observations o JOIN @ids i ON i.ObservationId = o.ObservationId;

COMMIT TRANSACTION;

SELECT 'batch observations remaining' AS report, COUNT(*) AS n
FROM dbo.Observations WHERE Notes LIKE '%TEST-CO-TEACHER5-20261214%';
