package com.example.courseenrollment.service;

import static com.example.courseenrollment.domain.Identifiers.isBlank;

import com.example.courseenrollment.domain.DropResult;
import com.example.courseenrollment.domain.DropStatus;
import com.example.courseenrollment.domain.EligibilityResult;
import com.example.courseenrollment.domain.EnrollmentResult;
import com.example.courseenrollment.domain.EnrollmentStatus;
import com.example.courseenrollment.domain.Learner;
import com.example.courseenrollment.domain.LearnerStatus;
import com.example.courseenrollment.domain.Offering;
import com.example.courseenrollment.domain.OfferingSummary;
import com.example.courseenrollment.domain.QueryStatus;
import com.example.courseenrollment.domain.RegistrationSnapshot;
import com.example.courseenrollment.domain.RegistrationState;
import com.example.courseenrollment.repository.InMemoryRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

/**
 * Holds every registration rule: enrollment, waitlisting, drop and FIFO-among-eligible promotion.
 *
 * <p>Every public method runs under one process-local lock and validates before it mutates, so each
 * enroll or drop (including its promotion) is a single atomic step. The lock does not coordinate
 * multiple processes.
 */
@Service
public class RegistrationService {

    private final InMemoryRepository repository;
    private final ReentrantLock lock = new ReentrantLock();

    public RegistrationService(InMemoryRepository repository) {
        this.repository = repository;
    }

    /**
     * Check order: valid input, known offering, known learner, already enrolled, already waitlisted,
     * prerequisites, then enroll if a seat is free or append to the waitlist. Only the final step mutates.
     */
    public EnrollmentResult enroll(String offeringId, String learnerId) {
        if (isBlank(offeringId) || isBlank(learnerId)) {
            return EnrollmentResult.of(EnrollmentStatus.INVALID_REQUEST);
        }
        return locked(() -> {
            Optional<Offering> offering = repository.findOffering(offeringId);
            if (offering.isEmpty()) {
                return EnrollmentResult.of(EnrollmentStatus.UNKNOWN_OFFERING);
            }
            Optional<Learner> learner = repository.findLearner(learnerId);
            if (learner.isEmpty()) {
                return EnrollmentResult.of(EnrollmentStatus.UNKNOWN_LEARNER);
            }
            List<String> enrolled = repository.enrolledLearnerIds();
            if (enrolled.contains(learnerId)) {
                return EnrollmentResult.of(EnrollmentStatus.ALREADY_ENROLLED);
            }
            List<String> waitlist = repository.waitlistedLearnerIds();
            if (waitlist.contains(learnerId)) {
                return EnrollmentResult.of(EnrollmentStatus.ALREADY_WAITLISTED);
            }
            List<String> missing = offering.get().missingPrerequisites(learner.get());
            if (!missing.isEmpty()) {
                return EnrollmentResult.prerequisitesNotMet(missing);
            }
            if (enrolled.size() < offering.get().capacity()) {
                repository.addEnrollment(learnerId);
                return EnrollmentResult.of(EnrollmentStatus.ENROLLED);
            }
            repository.appendToWaitlist(learnerId);
            return EnrollmentResult.waitlisted(waitlist.size() + 1);
        });
    }

    /**
     * Removes the enrollment, then promotes the earliest waitlisted learner who is eligible now. Ineligible
     * or stale (unknown learner) entries are skipped but kept in their original relative order. If nobody is
     * eligible the seat stays open.
     */
    public DropResult drop(String offeringId, String learnerId) {
        if (isBlank(offeringId) || isBlank(learnerId)) {
            return DropResult.of(DropStatus.INVALID_REQUEST);
        }
        return locked(() -> {
            Optional<Offering> offering = repository.findOffering(offeringId);
            if (offering.isEmpty()) {
                return DropResult.of(DropStatus.UNKNOWN_OFFERING);
            }
            if (repository.findLearner(learnerId).isEmpty()) {
                return DropResult.of(DropStatus.UNKNOWN_LEARNER);
            }
            if (!repository.enrolledLearnerIds().contains(learnerId)) {
                return DropResult.of(DropStatus.NOT_ENROLLED);
            }
            repository.removeEnrollment(learnerId);
            for (String candidateId : repository.waitlistedLearnerIds()) {
                if (isEligible(offering.get(), candidateId)) {
                    repository.removeFromWaitlist(candidateId);
                    repository.addEnrollment(candidateId);
                    return DropResult.promoted(candidateId);
                }
            }
            return DropResult.of(DropStatus.DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE);
        });
    }

    /** Adds or replaces a learner record. Waitlisted learners are re-validated only at promotion time. */
    public void saveLearner(Learner learner) {
        locked(() -> {
            repository.saveLearner(learner);
            return null;
        });
    }

    public OfferingSummary offeringSummary(String offeringId) {
        if (isBlank(offeringId)) {
            return OfferingSummary.failure(QueryStatus.INVALID_REQUEST);
        }
        return locked(() -> repository.findOffering(offeringId)
                .map(offering -> {
                    int enrolledCount = repository.enrolledLearnerIds().size();
                    return new OfferingSummary(
                            QueryStatus.OK,
                            offering.offeringId(),
                            offering.capacity(),
                            enrolledCount,
                            offering.capacity() - enrolledCount,
                            repository.waitlistedLearnerIds().size(),
                            offering.prerequisiteIds().stream().sorted().toList());
                })
                .orElseGet(() -> OfferingSummary.failure(QueryStatus.UNKNOWN_OFFERING)));
    }

    public EligibilityResult checkEligibility(String offeringId, String learnerId) {
        if (isBlank(offeringId) || isBlank(learnerId)) {
            return EligibilityResult.failure(QueryStatus.INVALID_REQUEST);
        }
        return locked(() -> {
            Optional<Offering> offering = repository.findOffering(offeringId);
            if (offering.isEmpty()) {
                return EligibilityResult.failure(QueryStatus.UNKNOWN_OFFERING);
            }
            Optional<Learner> learner = repository.findLearner(learnerId);
            if (learner.isEmpty()) {
                return EligibilityResult.failure(QueryStatus.UNKNOWN_LEARNER);
            }
            List<String> missing = offering.get().missingPrerequisites(learner.get());
            return new EligibilityResult(QueryStatus.OK, missing.isEmpty(), missing);
        });
    }

    public LearnerStatus learnerStatus(String offeringId, String learnerId) {
        if (isBlank(offeringId) || isBlank(learnerId)) {
            return LearnerStatus.failure(QueryStatus.INVALID_REQUEST);
        }
        return locked(() -> {
            if (repository.findOffering(offeringId).isEmpty()) {
                return LearnerStatus.failure(QueryStatus.UNKNOWN_OFFERING);
            }
            if (repository.findLearner(learnerId).isEmpty()) {
                return LearnerStatus.failure(QueryStatus.UNKNOWN_LEARNER);
            }
            if (repository.enrolledLearnerIds().contains(learnerId)) {
                return new LearnerStatus(QueryStatus.OK, RegistrationState.ENROLLED, null);
            }
            int index = repository.waitlistedLearnerIds().indexOf(learnerId);
            if (index >= 0) {
                return new LearnerStatus(QueryStatus.OK, RegistrationState.WAITLISTED, index + 1);
            }
            return new LearnerStatus(QueryStatus.OK, RegistrationState.NOT_REGISTERED, null);
        });
    }

    /** Full roster including learner IDs; empty if the offering is unknown. */
    public Optional<RegistrationSnapshot> snapshot(String offeringId) {
        return locked(() -> repository.findOffering(offeringId)
                .map(offering -> new RegistrationSnapshot(
                        offering.offeringId(),
                        offering.capacity(),
                        repository.enrolledLearnerIds(),
                        repository.waitlistedLearnerIds())));
    }

    /**
     * Asserts the state invariants: enrolled within capacity, no duplicates in either list, lists disjoint,
     * every enrolled learner meets the prerequisites.
     *
     * @throws IllegalStateException if any invariant is violated
     */
    public void checkInvariants() {
        locked(() -> {
            List<String> enrolled = repository.enrolledLearnerIds();
            List<String> waitlist = repository.waitlistedLearnerIds();
            Offering offering = repository.offering();
            check(enrolled.size() <= offering.capacity(), "enrolled count exceeds capacity");
            check(new HashSet<>(enrolled).size() == enrolled.size(), "duplicate enrollment");
            check(new HashSet<>(waitlist).size() == waitlist.size(), "duplicate waitlist entry");
            check(enrolled.stream().noneMatch(waitlist::contains), "learner both enrolled and waitlisted");
            check(enrolled.stream().allMatch(id -> isEligible(offering, id)), "enrolled learner is not eligible");
            return null;
        });
    }

    private boolean isEligible(Offering offering, String learnerId) {
        return repository.findLearner(learnerId)
                .map(learner -> offering.missingPrerequisites(learner).isEmpty())
                .orElse(false);
    }

    private static void check(boolean condition, String violation) {
        if (!condition) {
            throw new IllegalStateException("Invariant violated: " + violation);
        }
    }

    private <T> T locked(Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
