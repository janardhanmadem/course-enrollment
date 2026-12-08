package com.example.courseenrollment.api;

import com.example.courseenrollment.domain.DropResult;
import com.example.courseenrollment.domain.EligibilityResult;
import com.example.courseenrollment.domain.EnrollmentResult;
import com.example.courseenrollment.domain.Learner;
import com.example.courseenrollment.domain.LearnerStatus;
import com.example.courseenrollment.domain.OfferingSummary;
import com.example.courseenrollment.domain.QueryStatus;
import com.example.courseenrollment.domain.RegistrationSnapshot;
import com.example.courseenrollment.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin HTTP boundary: parses requests, calls {@link RegistrationService} and maps its result status to an
 * HTTP status. No business rules live here.
 */
@RestController
@RequestMapping("/api/v1")
public class RegistrationController {

    private final RegistrationService service;

    public RegistrationController(RegistrationService service) {
        this.service = service;
    }

    @PostMapping("/offerings/{offeringId}/enrollments")
    public ResponseEntity<EnrollmentResult> enroll(
            @PathVariable String offeringId, @Valid @RequestBody EnrollmentRequest request) {
        EnrollmentResult result = service.enroll(offeringId, request.learnerId());
        HttpStatus status = switch (result.status()) {
            case ENROLLED -> HttpStatus.CREATED;
            case WAITLISTED -> HttpStatus.ACCEPTED;
            case ALREADY_ENROLLED, ALREADY_WAITLISTED -> HttpStatus.CONFLICT;
            case PREREQUISITES_NOT_MET -> HttpStatus.UNPROCESSABLE_CONTENT;
            case UNKNOWN_OFFERING, UNKNOWN_LEARNER -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(result);
    }

    @DeleteMapping("/offerings/{offeringId}/enrollments/{learnerId}")
    public ResponseEntity<DropResult> drop(@PathVariable String offeringId, @PathVariable String learnerId) {
        DropResult result = service.drop(offeringId, learnerId);
        HttpStatus status = switch (result.status()) {
            case DROPPED_AND_PROMOTED, DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE -> HttpStatus.OK;
            case NOT_ENROLLED -> HttpStatus.CONFLICT;
            case UNKNOWN_OFFERING, UNKNOWN_LEARNER -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(result);
    }

    @GetMapping("/offerings/{offeringId}")
    public ResponseEntity<OfferingSummary> offeringSummary(@PathVariable String offeringId) {
        OfferingSummary result = service.offeringSummary(offeringId);
        return ResponseEntity.status(toHttpStatus(result.status())).body(result);
    }

    @GetMapping("/offerings/{offeringId}/waitlist")
    public ResponseEntity<RegistrationSnapshot> roster(@PathVariable String offeringId) {
        return ResponseEntity.of(service.snapshot(offeringId));
    }

    @GetMapping("/offerings/{offeringId}/learners/{learnerId}/eligibility")
    public ResponseEntity<EligibilityResult> eligibility(@PathVariable String offeringId, @PathVariable String learnerId) {
        EligibilityResult result = service.checkEligibility(offeringId, learnerId);
        return ResponseEntity.status(toHttpStatus(result.status())).body(result);
    }

    @GetMapping("/offerings/{offeringId}/learners/{learnerId}/status")
    public ResponseEntity<LearnerStatus> learnerStatus(@PathVariable String offeringId, @PathVariable String learnerId) {
        LearnerStatus result = service.learnerStatus(offeringId, learnerId);
        return ResponseEntity.status(toHttpStatus(result.status())).body(result);
    }

    /** Demo support: adds or replaces a learner record so eligibility changes can be exercised. */
    @PutMapping("/learners/{learnerId}")
    public ResponseEntity<Void> saveLearner(@PathVariable String learnerId, @Valid @RequestBody LearnerRequest request) {
        service.saveLearner(new Learner(learnerId, request.completedPrerequisiteIds()));
        return ResponseEntity.noContent().build();
    }

    private static HttpStatus toHttpStatus(QueryStatus status) {
        return switch (status) {
            case OK -> HttpStatus.OK;
            case UNKNOWN_OFFERING, UNKNOWN_LEARNER -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
    }
}
