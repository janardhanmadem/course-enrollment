package com.example.courseenrollment.domain;

import java.util.List;

/** Whether a learner meets an offering's prerequisites. {@code eligible} is null unless status is OK. */
public record EligibilityResult(QueryStatus status, Boolean eligible, List<String> missingPrerequisiteIds) {

    public static EligibilityResult failure(QueryStatus status) {
        return new EligibilityResult(status, null, List.of());
    }
}
