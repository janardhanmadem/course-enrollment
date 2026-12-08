package com.example.courseenrollment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Set;
import org.junit.jupiter.api.Test;

class OfferingTest {

    @Test
    void learnerWithAllPrerequisitesHasNoneMissing() {
        Offering offering = new Offering("CS101", 2, Set.of("MATH100", "ENG100"));
        Learner learner = new Learner("alice", Set.of("MATH100", "ENG100", "ART100"));

        assertThat(offering.missingPrerequisites(learner)).isEmpty();
    }

    @Test
    void missingPrerequisitesAreReportedInSortedOrder() {
        Offering offering = new Offering("CS101", 2, Set.of("MATH100", "ENG100", "BIO100"));
        Learner learner = new Learner("dave", Set.of("ENG100"));

        assertThat(offering.missingPrerequisites(learner)).containsExactly("BIO100", "MATH100");
    }

    @Test
    void offeringWithoutPrerequisitesAcceptsAnyLearner() {
        Offering offering = new Offering("CS101", 1, Set.of());

        assertThat(offering.missingPrerequisites(new Learner("dave", Set.of()))).isEmpty();
    }

    @Test
    void rejectsInvalidConstruction() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Offering(" ", 1, Set.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new Offering("CS101", -1, Set.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new Learner(null, Set.of()));
    }

    @Test
    void collectionsAreDefensivelyCopied() {
        var prerequisites = new java.util.HashSet<>(Set.of("MATH100"));
        Offering offering = new Offering("CS101", 1, prerequisites);
        prerequisites.add("ENG100");

        assertThat(offering.prerequisiteIds()).containsExactly("MATH100");
    }
}
