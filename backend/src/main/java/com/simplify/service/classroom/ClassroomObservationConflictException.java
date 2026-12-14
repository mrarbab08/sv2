package com.simplify.service.classroom;

/**
 * Thrown when a teacher ID already exists in the selected district + academic year.
 * The controller returns HTTP 409 with the existing authorised roster row so the page can
 * show the comparison dialog before the user explicitly overwrites or stops.
 */
public class ClassroomObservationConflictException extends RuntimeException {

    private final Object details;

    public ClassroomObservationConflictException(String message, Object details) {
        super(message);
        this.details = details;
    }

    public Object getDetails() {
        return details;
    }
}
