package com.simplify.service.growth;

import com.simplify.dto.growth.GrowthSheetUploadRequest;

import java.nio.file.Path;

/** Staged growth sheet waiting for background worker processing. */
public record QueuedGrowthUpload(
        int growthSheetUploadId,
        Path tempFile,
        GrowthSheetUploadRequest request,
        String fileName) {
}
