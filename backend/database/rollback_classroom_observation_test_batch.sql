-- Safe rollback for Classroom Observation TEST batch TEST-CO-20261213.
-- Deletes only observations whose feedback carries the batch marker, plus their ratings.
-- It never deletes teachers, campuses, templates, settings or uploads.
-- Safe to run more than once: a second run removes zero rows.
SET NOCOUNT ON;
SET QUOTED_IDENTIFIER ON;

BEGIN TRY
    BEGIN TRANSACTION;

    DECLARE @ids TABLE (ObservationId INT PRIMARY KEY);

    INSERT INTO @ids (ObservationId)
    SELECT o.ObservationId
    FROM dbo.Observations o
    WHERE o.Notes LIKE N'%TEST-CO-20261213%'
       OR o.Praise LIKE N'%TEST-CO-20261213%'
       OR o.AreaOfGrowth LIKE N'%TEST-CO-20261213%'
       OR o.NextActionStep LIKE N'%TEST-CO-20261213%'
       OR o.PreviousActionStep LIKE N'%TEST-CO-20261213%';

    DECLARE @removedObservations INT = (SELECT COUNT(*) FROM @ids);

    DELETE r
    FROM dbo.ObservationRatings r
    INNER JOIN @ids i ON i.ObservationId = r.ObservationId;
    DECLARE @removedRatings INT = @@ROWCOUNT;

    DELETE o
    FROM dbo.Observations o
    INNER JOIN @ids i ON i.ObservationId = o.ObservationId;

    COMMIT TRANSACTION;

    SELECT @removedObservations AS RemovedObservations, @removedRatings AS RemovedRatings;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
