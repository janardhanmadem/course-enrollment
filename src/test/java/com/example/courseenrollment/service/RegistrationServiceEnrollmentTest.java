package com.example.courseenrollment.service;

import static com.example.courseenrollment.service.RegistrationFixtures.OFFERING_ID;
import static com.example.courseenrollment.service.RegistrationFixtures.PREREQUISITE;
import static com.example.courseenrollment.service.RegistrationFixtures.fixture;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.courseenrollment.domain.EnrollmentResult;
import com.example.courseenrollment.domain.EnrollmentStatus;
import com.example.courseenrollment.service.RegistrationFixtures.Fixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class RegistrationServiceEnrollmentTest {

    @Test
    void t01_eligibleLearnerWithSeatAvailableIsEnrolled() {
        Fixture f = fixture(2, "alice");

        EnrollmentResult result = f.service().enroll(OFFERING_ID, "alice");

        assertThat(result.status()).isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(result.waitlistPosition()).isNull();
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("alice");
        assertThat(f.repository().waitlistedLearnerIds()).isEmpty();
        f.service().checkInvariants();
    }

    @Test
    void t02_eligibleLearnerJoinsWaitlistWhenFull() {
        Fixture f = fixture(1, "alice", "bob", "carol");
        f.service().enroll(OFFERING_ID, "alice");

        EnrollmentResult bob = f.service().enroll(OFFERING_ID, "bob");
        EnrollmentResult carol = f.service().enroll(OFFERING_ID, "carol");

        assertThat(bob.status()).isEqualTo(EnrollmentStatus.WAITLISTED);
        assertThat(bob.waitlistPosition()).isEqualTo(1);
        assertThat(carol.waitlistPosition()).isEqualTo(2);
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("alice");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob", "carol");
        f.service().checkInvariants();
    }

    @Test
    void t03_repeatEnrollmentDoesNotDuplicate() {
        Fixture f = fixture(2, "alice");
        f.service().enroll(OFFERING_ID, "alice");

        EnrollmentResult result = f.service().enroll(OFFERING_ID, "alice");

        assertThat(result.status()).isEqualTo(EnrollmentStatus.ALREADY_ENROLLED);
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("alice");
        f.service().checkInvariants();
    }

    @Test
    void alreadyEnrolledTakesPrecedenceOverChangedPrerequisites() {
        Fixture f = fixture(2, "alice");
        f.service().enroll(OFFERING_ID, "alice");
        f.makeIneligible("alice");

        assertThat(f.service().enroll(OFFERING_ID, "alice").status())
                .isEqualTo(EnrollmentStatus.ALREADY_ENROLLED);
    }

    @Test
    void t04_repeatRequestForWaitlistedLearnerDoesNotDuplicate() {
        Fixture f = fixture(1, "alice", "bob");
        f.service().enroll(OFFERING_ID, "alice");
        f.service().enroll(OFFERING_ID, "bob");

        EnrollmentResult result = f.service().enroll(OFFERING_ID, "bob");

        assertThat(result.status()).isEqualTo(EnrollmentStatus.ALREADY_WAITLISTED);
        assertThat(result.waitlistPosition()).isNull();
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob");
        f.service().checkInvariants();
    }

    @Test
    void t05_ineligibleLearnerIsNeitherEnrolledNorWaitlisted() {
        Fixture f = fixture(1);
        f.addIneligibleLearner("dave");

        EnrollmentResult result = f.service().enroll(OFFERING_ID, "dave");

        assertThat(result.status()).isEqualTo(EnrollmentStatus.PREREQUISITES_NOT_MET);
        assertThat(result.missingPrerequisiteIds()).containsExactly(PREREQUISITE);
        assertThat(f.repository().enrolledLearnerIds()).isEmpty();
        assertThat(f.repository().waitlistedLearnerIds()).isEmpty();
    }

    @Test
    void ineligibleLearnerIsNotWaitlistedWhenFull() {
        Fixture f = fixture(1, "alice");
        f.addIneligibleLearner("dave");
        f.service().enroll(OFFERING_ID, "alice");

        assertThat(f.service().enroll(OFFERING_ID, "dave").status())
                .isEqualTo(EnrollmentStatus.PREREQUISITES_NOT_MET);
        assertThat(f.repository().waitlistedLearnerIds()).isEmpty();
    }

    @Test
    void t12_unknownLearnerLeavesStateUnchanged() {
        Fixture f = fixture(1, "alice");

        assertThat(f.service().enroll(OFFERING_ID, "ghost").status())
                .isEqualTo(EnrollmentStatus.UNKNOWN_LEARNER);
        assertThat(f.repository().enrolledLearnerIds()).isEmpty();
        assertThat(f.repository().waitlistedLearnerIds()).isEmpty();
    }

    @Test
    void t13_unknownOfferingLeavesStateUnchanged() {
        Fixture f = fixture(1, "alice");

        assertThat(f.service().enroll("CS999", "alice").status())
                .isEqualTo(EnrollmentStatus.UNKNOWN_OFFERING);
        assertThat(f.repository().enrolledLearnerIds()).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void t14_blankIdentifiersAreInvalid(String blank) {
        Fixture f = fixture(1, "alice");

        assertThat(f.service().enroll(blank, "alice").status()).isEqualTo(EnrollmentStatus.INVALID_REQUEST);
        assertThat(f.service().enroll(OFFERING_ID, blank).status()).isEqualTo(EnrollmentStatus.INVALID_REQUEST);
        assertThat(f.repository().enrolledLearnerIds()).isEmpty();
    }
}
