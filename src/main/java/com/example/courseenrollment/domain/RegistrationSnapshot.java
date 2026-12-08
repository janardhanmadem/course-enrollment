package com.example.courseenrollment.domain;

import java.util.List;

/** Full roster of the offering, for the demo API and tests. Lists are in enrollment / queue order. */
public record RegistrationSnapshot(String offeringId, int capacity, List<String> enrolled, List<String> waitlist) {

    public RegistrationSnapshot {
        enrolled = List.copyOf(enrolled);
        waitlist = List.copyOf(waitlist);
    }
}
