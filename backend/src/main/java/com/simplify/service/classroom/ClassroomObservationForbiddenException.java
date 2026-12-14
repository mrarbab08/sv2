package com.simplify.service.classroom;

/** Thrown when the signed-in user's active role does not allow the classroom-observation action. */
public class ClassroomObservationForbiddenException extends RuntimeException {

    public ClassroomObservationForbiddenException(String message) {
        super(message);
    }
}
