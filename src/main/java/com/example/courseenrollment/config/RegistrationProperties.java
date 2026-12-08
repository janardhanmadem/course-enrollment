package com.example.courseenrollment.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Seed data for the single offering and its learners, bound from {@code registration.*}. */
@Validated
@ConfigurationProperties(prefix = "registration")
public record RegistrationProperties(@Valid @NotNull OfferingProperties offering, @Valid List<LearnerProperties> learners) {

    public RegistrationProperties {
        learners = learners == null ? List.of() : List.copyOf(learners);
    }

    public record OfferingProperties(@NotBlank String id, @PositiveOrZero int capacity, List<@NotBlank String> prerequisiteIds) {

        public OfferingProperties {
            prerequisiteIds = prerequisiteIds == null ? List.of() : List.copyOf(prerequisiteIds);
        }
    }

    public record LearnerProperties(@NotBlank String id, List<@NotBlank String> completedPrerequisiteIds) {

        public LearnerProperties {
            completedPrerequisiteIds = completedPrerequisiteIds == null ? List.of() : List.copyOf(completedPrerequisiteIds);
        }
    }
}
