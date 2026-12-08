package com.example.courseenrollment.domain;

import java.util.Objects;
import java.util.Set;

/** A learner and the prerequisite IDs they have completed. */
public record Learner(String learnerId, Set<String> completedPrerequisiteIds) {

    public Learner {
        Identifiers.requireNonBlank(learnerId, "learnerId");
        completedPrerequisiteIds = Set.copyOf(Objects.requireNonNull(completedPrerequisiteIds, "completedPrerequisiteIds"));
    }
}
