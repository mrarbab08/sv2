package com.simplify.service.campus;

import java.util.List;

public class InvalidGradeIdsException extends IllegalArgumentException {

    private final List<Integer> missingGradeIds;

    public InvalidGradeIdsException(List<Integer> missingGradeIds) {
        super("Grade IDs not found: " + missingGradeIds);
        this.missingGradeIds = List.copyOf(missingGradeIds);
    }

    public List<Integer> getMissingGradeIds() {
        return missingGradeIds;
    }
}
