package com.simplify.service.growth;

import com.simplify.repository.GrowthSheetUploadRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GrowthSheetUploadStatusService {

    private static final String STATUS_FAILED = "Failed";

    private final GrowthSheetUploadRepository uploadRepository;

    public GrowthSheetUploadStatusService(GrowthSheetUploadRepository uploadRepository) {
        this.uploadRepository = uploadRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(int uploadId, String message) {
        uploadRepository.findById(uploadId).ifPresent(upload -> {
            upload.setStatus(STATUS_FAILED);
            upload.setErrorMessage(message);
            uploadRepository.save(upload);
        });
    }
}
