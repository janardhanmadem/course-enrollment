package com.example.courseenrollment.domain;

/**
 * Result of {@code drop}.
 *
 * @param promotedLearnerId present only for {@link DropStatus#DROPPED_AND_PROMOTED}
 */
public record DropResult(DropStatus status, String message, String promotedLearnerId) {

    public static DropResult of(DropStatus status) {
        return new DropResult(status, status.message(), null);
    }

    public static DropResult promoted(String learnerId) {
        return new DropResult(DropStatus.DROPPED_AND_PROMOTED, DropStatus.DROPPED_AND_PROMOTED.message(), learnerId);
    }
}
