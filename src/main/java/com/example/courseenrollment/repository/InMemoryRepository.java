package com.example.courseenrollment.repository;

import com.example.courseenrollment.domain.Learner;
import com.example.courseenrollment.domain.Offering;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * State only, no business rules. Holds one offering, the known learners, the enrolled list and the waitlist
 * (index 0 = earliest). Reads return copies.
 *
 * <p>Not thread-safe: all registration changes must go through
 * {@link com.example.courseenrollment.service.RegistrationService}, which serializes access with its lock.
 * Data lives in memory and is lost when the process exits.
 */
public class InMemoryRepository {

    private final Offering offering;
    private final Map<String, Learner> learners = new HashMap<>();
    private final List<String> enrolled = new ArrayList<>();
    private final List<String> waitlist = new ArrayList<>();

    public InMemoryRepository(Offering offering) {
        this.offering = Objects.requireNonNull(offering, "offering");
    }

    public Offering offering() {
        return offering;
    }

    public Optional<Offering> findOffering(String offeringId) {
        return offering.offeringId().equals(offeringId) ? Optional.of(offering) : Optional.empty();
    }

    public Optional<Learner> findLearner(String learnerId) {
        return Optional.ofNullable(learners.get(learnerId));
    }

    public void saveLearner(Learner learner) {
        learners.put(learner.learnerId(), learner);
    }

    /** Test/demo helper only: learner removal is not a supported registration operation. */
    public void removeLearner(String learnerId) {
        learners.remove(learnerId);
    }

    public List<String> enrolledLearnerIds() {
        return List.copyOf(enrolled);
    }

    public List<String> waitlistedLearnerIds() {
        return List.copyOf(waitlist);
    }

    public void addEnrollment(String learnerId) {
        enrolled.add(learnerId);
    }

    public void removeEnrollment(String learnerId) {
        enrolled.remove(learnerId);
    }

    public void appendToWaitlist(String learnerId) {
        waitlist.add(learnerId);
    }

    public void removeFromWaitlist(String learnerId) {
        waitlist.remove(learnerId);
    }
}
