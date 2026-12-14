package com.simplify.service.subject;

import java.util.List;

public class InvalidSubjectIdsException extends IllegalArgumentException {

    private final List<Integer> missingSubjectIds;

    public InvalidSubjectIdsException(List<Integer> missingSubjectIds) {
        super("Subject IDs not found: " + missingSubjectIds);
        this.missingSubjectIds = List.copyOf(missingSubjectIds);
    }

    public List<Integer> getMissingSubjectIds() {
        return missingSubjectIds;
    }
}
