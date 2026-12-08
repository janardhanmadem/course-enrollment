package com.example.courseenrollment.config;

import com.example.courseenrollment.domain.Learner;
import com.example.courseenrollment.domain.Offering;
import com.example.courseenrollment.repository.InMemoryRepository;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RegistrationProperties.class)
public class RegistrationConfig {

    @Bean
    public InMemoryRepository inMemoryRepository(RegistrationProperties properties) {
        RegistrationProperties.OfferingProperties offering = properties.offering();
        InMemoryRepository repository = new InMemoryRepository(
                new Offering(offering.id(), offering.capacity(), Set.copyOf(offering.prerequisiteIds())));
        properties.learners().forEach(learner -> repository.saveLearner(
                new Learner(learner.id(), Set.copyOf(learner.completedPrerequisiteIds()))));
        return repository;
    }
}
