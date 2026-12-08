package com.example.courseenrollment.service;

import static com.example.courseenrollment.service.RegistrationFixtures.OFFERING_ID;
import static com.example.courseenrollment.service.RegistrationFixtures.fixture;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.courseenrollment.domain.EnrollmentResult;
import com.example.courseenrollment.domain.EnrollmentStatus;
import com.example.courseenrollment.service.RegistrationFixtures.Fixture;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.RepeatedTest;

class RegistrationServiceConcurrencyTest {

    private static final int LEARNERS = 16;

    @RepeatedTest(20)
    void t15_concurrentRequestsForLastSeatEnrollExactlyOne() throws Exception {
        String[] ids = IntStream.range(0, LEARNERS).mapToObj(i -> "learner-" + i).toArray(String[]::new);
        Fixture f = fixture(1, ids);
        CountDownLatch start = new CountDownLatch(1);

        List<Callable<EnrollmentResult>> tasks = new ArrayList<>();
        for (String id : ids) {
            tasks.add(() -> {
                start.await();
                return f.service().enroll(OFFERING_ID, id);
            });
        }

        List<EnrollmentResult> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(LEARNERS)) {
            List<Future<EnrollmentResult>> futures = tasks.stream().map(pool::submit).toList();
            start.countDown();
            for (Future<EnrollmentResult> future : futures) {
                results.add(future.get());
            }
        }

        assertThat(results).filteredOn(r -> r.status() == EnrollmentStatus.ENROLLED).hasSize(1);
        assertThat(results).filteredOn(r -> r.status() == EnrollmentStatus.WAITLISTED).hasSize(LEARNERS - 1);
        assertThat(f.repository().enrolledLearnerIds()).hasSize(1);
        assertThat(f.repository().waitlistedLearnerIds()).hasSize(LEARNERS - 1);
        f.service().checkInvariants();
    }

    @RepeatedTest(20)
    void concurrentDropsAndEnrollmentsKeepInvariants() throws Exception {
        String[] ids = IntStream.range(0, LEARNERS).mapToObj(i -> "learner-" + i).toArray(String[]::new);
        Fixture f = fixture(4, ids);
        for (String id : ids) {
            f.service().enroll(OFFERING_ID, id);
        }
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(LEARNERS)) {
            List<Future<?>> futures = new ArrayList<>();
            for (String id : ids) {
                futures.add(pool.submit(() -> {
                    start.await();
                    f.service().drop(OFFERING_ID, id);
                    return f.service().enroll(OFFERING_ID, id);
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }

        f.service().checkInvariants();
        assertThat(f.repository().enrolledLearnerIds()).hasSize(4);
        assertThat(f.repository().enrolledLearnerIds().size() + f.repository().waitlistedLearnerIds().size())
                .isEqualTo(LEARNERS);
    }
}
