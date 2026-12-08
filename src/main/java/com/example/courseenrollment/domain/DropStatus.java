package com.example.courseenrollment.domain;

/** Outcome of a drop request. Callers branch on this value, never on message text. */
public enum DropStatus {
    DROPPED_AND_PROMOTED("Learner dropped; the earliest eligible waitlisted learner was promoted."),
    DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE("Learner dropped; no eligible waitlisted learner, so the seat is open."),
    NOT_ENROLLED("Learner is not enrolled."),
    UNKNOWN_OFFERING("Offering not found."),
    UNKNOWN_LEARNER("Learner not found."),
    INVALID_REQUEST("Offering ID and learner ID are required.");

    private final String message;

    DropStatus(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
