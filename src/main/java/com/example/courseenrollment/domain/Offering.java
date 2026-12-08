package com.example.courseenrollment.domain;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The single course offering: its seat capacity and the prerequisites a learner must have completed.
 */
public record Offering(String offeringId, int capacity, Set<String> prerequisiteIds) {

    public Offering {
        Identifiers.requireNonBlank(offeringId, "offeringId");
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity must not be negative");
        }
        prerequisiteIds = Set.copyOf(Objects.requireNonNull(prerequisiteIds, "prerequisiteIds"));
    }

    /**
     * The prerequisite rule: a learner is eligible iff every prerequisite of this offering is in the
     * learner's completed set. Used for enrollment, promotion and eligibility queries alike.
     *
     * @return the unmet prerequisite IDs in sorted order; empty when the learner is eligible
     */
    public List<String> missingPrerequisites(Learner learner) {
        return prerequisiteIds.stream()
                .filter(id -> !learner.completedPrerequisiteIds().contains(id))
                .sorted()
                .toList();
    }
}
