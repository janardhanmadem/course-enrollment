package com.example.courseenrollment.domain;

import java.util.List;

/**
 * Result of {@code enroll}.
 *
 * @param waitlistPosition 1-based position, present only for {@link EnrollmentStatus#WAITLISTED}
 * @param missingPrerequisiteIds non-empty only for {@link EnrollmentStatus#PREREQUISITES_NOT_MET}
 */
public record EnrollmentResult(
        EnrollmentStatus status, String message, Integer waitlistPosition, List<String> missingPrerequisiteIds) {

    public EnrollmentResult {
        missingPrerequisiteIds = List.copyOf(missingPrerequisiteIds);
    }

    public static EnrollmentResult of(EnrollmentStatus status) {
        return new EnrollmentResult(status, status.message(), null, List.of());
    }

    public static EnrollmentResult waitlisted(int position) {
        return new EnrollmentResult(EnrollmentStatus.WAITLISTED, EnrollmentStatus.WAITLISTED.message(), position, List.of());
    }

    public static EnrollmentResult prerequisitesNotMet(List<String> missing) {
        EnrollmentStatus status = EnrollmentStatus.PREREQUISITES_NOT_MET;
        return new EnrollmentResult(status, status.message(), null, missing);
    }
}
