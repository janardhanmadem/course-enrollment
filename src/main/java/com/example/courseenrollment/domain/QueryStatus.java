package com.example.courseenrollment.domain;

/** Outcome shared by the read-only queries. */
public enum QueryStatus {
    OK,
    UNKNOWN_OFFERING,
    UNKNOWN_LEARNER,
    INVALID_REQUEST
}
