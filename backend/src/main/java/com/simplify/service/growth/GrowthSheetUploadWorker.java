package com.simplify.service.growth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;

/**
 * Background worker queue for growth sheet uploads. Keeps HTTP requests fast while
 * large files (40k+ rows) are parsed and persisted off the request thread.
 */
@Component
public class GrowthSheetUploadWorker {

    private static final Logger log = LoggerFactory.getLogger(GrowthSheetUploadWorker.class);

    private final TaskExecutor uploadTaskExecutor;
    private final GrowthSheetUploadService uploadService;
    private final GrowthSheetUploadStatusService uploadStatusService;

    public GrowthSheetUploadWorker(
            @Qualifier("uploadTaskExecutor") TaskExecutor uploadTaskExecutor,
            GrowthSheetUploadService uploadService,
            GrowthSheetUploadStatusService uploadStatusService) {
        this.uploadTaskExecutor = uploadTaskExecutor;
        this.uploadService = uploadService;
        this.uploadStatusService = uploadStatusService;
    }

    /**
     * Enqueues a staged upload for background processing.
     *
     * @throws TaskRejectedException when the worker queue is full
     */
    public void enqueue(QueuedGrowthUpload job) {
        log.debug("Enqueue growth upload id={} file={}", job.growthSheetUploadId(), job.fileName());
        uploadTaskExecutor.execute(() -> {
            try {
                uploadService.processQueuedUpload(job);
            } catch (Exception e) {
                log.error("Unhandled growth upload worker failure id={}", job.growthSheetUploadId(), e);
                uploadStatusService.markFailed(job.growthSheetUploadId(), e.getMessage());
            }
        });
    }
}
