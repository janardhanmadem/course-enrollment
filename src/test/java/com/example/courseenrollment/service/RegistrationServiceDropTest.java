package com.example.courseenrollment.service;

import static com.example.courseenrollment.service.RegistrationFixtures.OFFERING_ID;
import static com.example.courseenrollment.service.RegistrationFixtures.fixture;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.courseenrollment.domain.DropResult;
import com.example.courseenrollment.domain.DropStatus;
import com.example.courseenrollment.service.RegistrationFixtures.Fixture;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RegistrationServiceDropTest {

    /** Capacity 1: alice enrolled, then the given learners waitlisted in order. */
    private static Fixture fullWithWaitlist(String... waitlisted) {
        String[] learnerIds = Stream.concat(Stream.of("alice"), Stream.of(waitlisted)).toArray(String[]::new);
        Fixture f = fixture(1, learnerIds);
        for (String learnerId : learnerIds) {
            f.service().enroll(OFFERING_ID, learnerId);
        }
        return f;
    }

    @Test
    void t06_dropPromotesEligibleWaitlistedLearner() {
        Fixture f = fullWithWaitlist("bob");

        DropResult result = f.service().drop(OFFERING_ID, "alice");

        assertThat(result.status()).isEqualTo(DropStatus.DROPPED_AND_PROMOTED);
        assertThat(result.promotedLearnerId()).isEqualTo("bob");
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("bob");
        assertThat(f.repository().waitlistedLearnerIds()).isEmpty();
        f.service().checkInvariants();
    }

    @Test
    void t07_earliestEligibleLearnerIsPromotedAndOrderPreserved() {
        Fixture f = fullWithWaitlist("bob", "carol", "erin");

        DropResult result = f.service().drop(OFFERING_ID, "alice");

        assertThat(result.promotedLearnerId()).isEqualTo("bob");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("carol", "erin");
        f.service().checkInvariants();
    }

    @Test
    void t08_ineligibleHeadIsSkippedAndRetained() {
        Fixture f = fullWithWaitlist("bob", "carol", "erin");
        f.makeIneligible("bob");

        DropResult result = f.service().drop(OFFERING_ID, "alice");

        assertThat(result.status()).isEqualTo(DropStatus.DROPPED_AND_PROMOTED);
        assertThat(result.promotedLearnerId()).isEqualTo("carol");
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("carol");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob", "erin");
        f.service().checkInvariants();
    }

    @Test
    void t09_noEligibleCandidateLeavesSeatOpenAndQueueRetained() {
        Fixture f = fullWithWaitlist("bob", "carol");
        f.makeIneligible("bob");
        f.makeIneligible("carol");

        DropResult result = f.service().drop(OFFERING_ID, "alice");

        assertThat(result.status()).isEqualTo(DropStatus.DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE);
        assertThat(result.promotedLearnerId()).isNull();
        assertThat(f.repository().enrolledLearnerIds()).isEmpty();
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob", "carol");
        f.service().checkInvariants();
    }

    @Test
    void dropWithEmptyWaitlistLeavesSeatOpen() {
        Fixture f = fullWithWaitlist();

        assertThat(f.service().drop(OFFERING_ID, "alice").status())
                .isEqualTo(DropStatus.DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE);
        assertThat(f.repository().enrolledLearnerIds()).isEmpty();
    }

    @Test
    void t10_dropOfLearnerNotEnrolledChangesNothing() {
        Fixture f = fullWithWaitlist("bob");

        DropResult result = f.service().drop(OFFERING_ID, "bob");

        assertThat(result.status()).isEqualTo(DropStatus.NOT_ENROLLED);
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("alice");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob");
    }

    @Test
    void t11_repeatDropIsRejectedWithoutSecondPromotion() {
        Fixture f = fullWithWaitlist("bob", "carol");
        f.service().drop(OFFERING_ID, "alice");

        DropResult again = f.service().drop(OFFERING_ID, "alice");

        assertThat(again.status()).isEqualTo(DropStatus.NOT_ENROLLED);
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("bob");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("carol");
        f.service().checkInvariants();
    }

    @Test
    void unknownAndInvalidDropsChangeNothing() {
        Fixture f = fullWithWaitlist("bob");

        assertThat(f.service().drop(OFFERING_ID, "ghost").status()).isEqualTo(DropStatus.UNKNOWN_LEARNER);
        assertThat(f.service().drop("CS999", "alice").status()).isEqualTo(DropStatus.UNKNOWN_OFFERING);
        assertThat(f.service().drop(OFFERING_ID, " ").status()).isEqualTo(DropStatus.INVALID_REQUEST);
        assertThat(f.service().drop(null, "alice").status()).isEqualTo(DropStatus.INVALID_REQUEST);
        assertThat(f.repository().enrolledLearnerIds()).containsExactly("alice");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob");
    }

    @Test
    void t16_staleWaitlistEntryIsSkippedAndRetained() {
        Fixture f = fullWithWaitlist("bob", "carol");
        f.repository().removeLearner("bob");

        DropResult result = f.service().drop(OFFERING_ID, "alice");

        assertThat(result.promotedLearnerId()).isEqualTo("carol");
        assertThat(f.repository().waitlistedLearnerIds()).containsExactly("bob");
    }
}
