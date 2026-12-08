package com.example.courseenrollment.domain;

/**
 * A learner's state in an offering. {@code state} is null unless status is OK.
 *
 * @param waitlistPosition 1-based position, present only for {@link RegistrationState#WAITLISTED}
 */
public record LearnerStatus(QueryStatus status, RegistrationState state, Integer waitlistPosition) {

    public static LearnerStatus failure(QueryStatus status) {
        return new LearnerStatus(status, null, null);
    }
}
