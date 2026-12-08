package com.example.courseenrollment.domain;

import java.util.List;

/** Counts for an offering; never lists learner IDs. Numeric fields are null unless status is OK. */
public record OfferingSummary(
        QueryStatus status,
        String offeringId,
        Integer capacity,
        Integer enrolledCount,
        Integer seatsAvailable,
        Integer waitlistCount,
        List<String> prerequisiteIds) {

    public static OfferingSummary failure(QueryStatus status) {
        return new OfferingSummary(status, null, null, null, null, null, List.of());
    }
}
