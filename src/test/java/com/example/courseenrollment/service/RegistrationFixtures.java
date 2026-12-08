package com.example.courseenrollment.service;

import com.example.courseenrollment.domain.Learner;
import com.example.courseenrollment.domain.Offering;
import com.example.courseenrollment.repository.InMemoryRepository;
import java.util.Set;

/** Builds an isolated service over a fresh in-memory repository for each test. */
final class RegistrationFixtures {

    static final String OFFERING_ID = "CS101";
    static final String PREREQUISITE = "MATH100";

    private RegistrationFixtures() {
    }

    /** One offering requiring MATH100, with every given learner eligible (has completed MATH100). */
    static Fixture fixture(int capacity, String... learnerIds) {
        InMemoryRepository repository =
                new InMemoryRepository(new Offering(OFFERING_ID, capacity, Set.of(PREREQUISITE)));
        for (String learnerId : learnerIds) {
            repository.saveLearner(new Learner(learnerId, Set.of(PREREQUISITE)));
        }
        return new Fixture(repository, new RegistrationService(repository));
    }

    record Fixture(InMemoryRepository repository, RegistrationService service) {

        void addIneligibleLearner(String learnerId) {
            repository.saveLearner(new Learner(learnerId, Set.of()));
        }

        void makeIneligible(String learnerId) {
            service.saveLearner(new Learner(learnerId, Set.of()));
        }
    }
}
