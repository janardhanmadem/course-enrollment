package com.example.courseenrollment.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Exercises the HTTP boundary against the real service, seeded from application.yml
 * (CS101, capacity 2, prerequisite MATH100; alice, bob, carol, erin eligible; dave not).
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RegistrationControllerTest {

    private static final String BASE = "/api/v1/offerings/CS101";

    @Autowired
    private MockMvc mvc;

    private ResultActions enroll(String learnerId) throws Exception {
        return mvc.perform(post(BASE + "/enrollments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"learnerId\":\"" + learnerId + "\"}"));
    }

    @Test
    void enrollReturnsCreatedThenConflictOnDuplicate() throws Exception {
        enroll("alice").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ENROLLED"));
        enroll("alice").andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("ALREADY_ENROLLED"));
    }

    @Test
    void fullOfferingWaitlistsWithPosition() throws Exception {
        enroll("alice");
        enroll("bob");

        enroll("carol").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.waitlistPosition").value(1));
    }

    @Test
    void ineligibleAndUnknownRequestsAreRejected() throws Exception {
        enroll("dave").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value("PREREQUISITES_NOT_MET"))
                .andExpect(jsonPath("$.missingPrerequisiteIds[0]").value("MATH100"));
        enroll("ghost").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("UNKNOWN_LEARNER"));
        mvc.perform(post("/api/v1/offerings/CS999/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"alice\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("UNKNOWN_OFFERING"));
    }

    @Test
    void malformedRequestBodyIsBadRequest() throws Exception {
        mvc.perform(post(BASE + "/enrollments").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/enrollments").contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dropPromotesThenRepeatDropConflicts() throws Exception {
        enroll("alice");
        enroll("bob");
        enroll("carol");

        mvc.perform(delete(BASE + "/enrollments/alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROPPED_AND_PROMOTED"))
                .andExpect(jsonPath("$.promotedLearnerId").value("carol"));
        mvc.perform(delete(BASE + "/enrollments/alice"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("NOT_ENROLLED"));
        mvc.perform(get(BASE + "/waitlist"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled[0]").value("bob"))
                .andExpect(jsonPath("$.enrolled[1]").value("carol"))
                .andExpect(jsonPath("$.waitlist").isEmpty());
    }

    @Test
    void readOnlyQueries() throws Exception {
        enroll("alice");

        mvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(2))
                .andExpect(jsonPath("$.enrolledCount").value(1))
                .andExpect(jsonPath("$.seatsAvailable").value(1));
        mvc.perform(get(BASE + "/learners/alice/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ENROLLED"));
        mvc.perform(get(BASE + "/learners/dave/eligibility"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false));
        mvc.perform(get("/api/v1/offerings/CS999")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/offerings/CS999/waitlist")).andExpect(status().isNotFound());
    }

    @Test
    void updatingLearnerChangesEligibility() throws Exception {
        mvc.perform(put("/api/v1/learners/dave")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedPrerequisiteIds\":[\"MATH100\"]}"))
                .andExpect(status().isNoContent());

        mvc.perform(get(BASE + "/learners/dave/eligibility"))
                .andExpect(jsonPath("$.eligible").value(true));
    }

    @Test
    void learnerUpdateRequiresPrerequisiteList() throws Exception {
        mvc.perform(put("/api/v1/learners/dave").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }
}
