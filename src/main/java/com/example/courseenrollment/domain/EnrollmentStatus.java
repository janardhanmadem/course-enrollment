package com.example.courseenrollment.domain;

/** Outcome of an enrollment request. Callers branch on this value, never on message text. */
public enum EnrollmentStatus {
    ENROLLED("Learner enrolled."),
    WAITLISTED("Offering is full; learner added to the waitlist."),
    ALREADY_ENROLLED("Learner is already enrolled."),
    ALREADY_WAITLISTED("Learner is already on the waitlist."),
    PREREQUISITES_NOT_MET("Learner has not completed the required prerequisites."),
    UNKNOWN_OFFERING("Offering not found."),
    UNKNOWN_LEARNER("Learner not found."),
    INVALID_REQUEST("Offering ID and learner ID are required.");

    private final String message;

    EnrollmentStatus(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
