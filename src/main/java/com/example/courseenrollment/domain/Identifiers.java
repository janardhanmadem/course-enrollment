package com.example.courseenrollment.domain;

/** Identifier validation shared by the domain and the service. */
public final class Identifiers {

    private Identifiers() {
    }

    public static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    static void requireNonBlank(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}
