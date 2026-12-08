package com.example.courseenrollment.api;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

public record LearnerRequest(@NotNull Set<@NotNull String> completedPrerequisiteIds) {
}
