package com.example.courseenrollment.service;

import static com.example.courseenrollment.service.RegistrationFixtures.OFFERING_ID;
import static com.example.courseenrollment.service.RegistrationFixtures.PREREQUISITE;
import static com.example.courseenrollment.service.RegistrationFixtures.fixture;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.courseenrollment.domain.EligibilityResult;
import com.example.courseenrollment.domain.LearnerStatus;
import com.example.courseenrollment.domain.OfferingSummary;
import com.example.courseenrollment.domain.QueryStatus;
import com.example.courseenrollment.domain.RegistrationState;
import com.example.courseenrollment.service.RegistrationFixtures.Fixture;
import org.junit.jupiter.api.Test;

class RegistrationServiceQueryTest {

    @Test
    void offeringSummaryReportsCountsOnly() {
        Fixture f = fixture(1, "alice", "bob");
        f.service().enroll(OFFERING_ID, "alice");
        f.service().enroll(OFFERING_ID, "bob");

        OfferingSummary summary = f.service().offeringSummary(OFFERING_ID);

        assertThat(summary.status()).isEqualTo(QueryStatus.OK);
        assertThat(summary.capacity()).isEqualTo(1);
        assertThat(summary.enrolledCount()).isEqualTo(1);
        assertThat(summary.seatsAvailable()).isZero();
        assertThat(summary.waitlistCount()).isEqualTo(1);
        assertThat(summary.prerequisiteIds()).containsExactly(PREREQUISITE);
    }

    @Test
    void offeringSummaryRejectsUnknownAndInvalidOffering() {
        Fixture f = fixture(1);

        assertThat(f.service().offeringSummary("CS999").status()).isEqualTo(QueryStatus.UNKNOWN_OFFERING);
        assertThat(f.service().offeringSummary(" ").status()).isEqualTo(QueryStatus.INVALID_REQUEST);
    }

    @Test
    void eligibilityUsesTheEnrollmentRule() {
        Fixture f = fixture(1, "alice");
        f.addIneligibleLearner("dave");

        EligibilityResult alice = f.service().checkEligibility(OFFERING_ID, "alice");
        EligibilityResult dave = f.service().checkEligibility(OFFERING_ID, "dave");

        assertThat(alice.status()).isEqualTo(QueryStatus.OK);
        assertThat(alice.eligible()).isTrue();
        assertThat(alice.missingPrerequisiteIds()).isEmpty();
        assertThat(dave.eligible()).isFalse();
        assertThat(dave.missingPrerequisiteIds()).containsExactly(PREREQUISITE);
        assertThat(f.service().checkEligibility(OFFERING_ID, "ghost").status())
                .isEqualTo(QueryStatus.UNKNOWN_LEARNER);
    }

    @Test
    void learnerStatusReportsStateAndOneBasedWaitlistPosition() {
        Fixture f = fixture(1, "alice", "bob", "carol", "erin");
        f.service().enroll(OFFERING_ID, "alice");
        f.service().enroll(OFFERING_ID, "bob");
        f.service().enroll(OFFERING_ID, "carol");

        LearnerStatus alice = f.service().learnerStatus(OFFERING_ID, "alice");
        LearnerStatus carol = f.service().learnerStatus(OFFERING_ID, "carol");
        LearnerStatus erin = f.service().learnerStatus(OFFERING_ID, "erin");

        assertThat(alice.state()).isEqualTo(RegistrationState.ENROLLED);
        assertThat(alice.waitlistPosition()).isNull();
        assertThat(carol.state()).isEqualTo(RegistrationState.WAITLISTED);
        assertThat(carol.waitlistPosition()).isEqualTo(2);
        assertThat(erin.state()).isEqualTo(RegistrationState.NOT_REGISTERED);
        assertThat(f.service().learnerStatus("CS999", "alice").status())
                .isEqualTo(QueryStatus.UNKNOWN_OFFERING);
    }

    @Test
    void queriesDoNotMutateState() {
        Fixture f = fixture(1, "alice", "bob");
        f.service().enroll(OFFERING_ID, "alice");
        f.service().enroll(OFFERING_ID, "bob");

        f.service().offeringSummary(OFFERING_ID);
        f.service().checkEligibility(OFFERING_ID, "bob");
        f.service().learnerStatus(OFFERING_ID, "bob");

        assertThat(f.repository().enrolledLearnerIds()).containsExactly("alice");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob");
    }
}
