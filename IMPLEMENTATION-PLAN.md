# Course Registration & Waitlist — Implementation Plan

**Assessment:** Focused AI-Assisted Engineering Assessment: Course Waitlist  
**Implementation strategy:** Core registration engine first; verify every assessment acceptance criterion.  
**Stack:** Java 21, Spring Boot 4.2.0, Maven, JUnit 5 (see §3.2 and §13).  
**Status:** Implemented. §13 is the design specification as built.

---

## 1. Objective

Deliver a small, reliable service slice for **one course offering** that supports:

- Enrolling an eligible learner when capacity is available.
- Adding an eligible learner to the waitlist when the offering is full.
- Preventing duplicate enrollment and duplicate waitlist entries.
- Dropping an enrolled learner.
- Promoting the earliest eligible waitlisted learner when a seat opens.
- Returning clear outcomes for invalid, duplicate, or ineligible requests.
- Demonstrating responsible AI-assisted engineering through a truthful prompt/use record and independent verification.

---

## 2. Source Requirements and Scope

This section is based on the supplied *Focused AI-Assisted Engineering Assessment: Course Waitlist*.

### 2.1 Required acceptance criteria

| ID | Assessment requirement | Evidence to produce |
|---|---|---|
| AC1 | Enrollment succeeds when capacity remains and the learner satisfies the stated prerequisite rule. | Core service test and, if applicable, API test. |
| AC2 | When full, an eligible learner joins the waitlist once; duplicate enrollment requests do not create duplicate records. | Full-capacity and duplicate-request tests. |
| AC3 | Dropping an enrolled learner opens a seat and promotes the earliest eligible waitlisted learner according to the documented policy. | Drop-and-promotion FIFO test. |
| AC4 | An ineligible learner is not enrolled or promoted; the documented skip/retain policy is applied consistently. | Prerequisite failure and ineligible-at-front-of-queue tests. |
| AC5 | Invalid requests and duplicate drops return clear results without corrupting enrollment, capacity, or waitlist state. | Invalid-input and repeated-drop tests plus state assertions. |
| AC6 | Tests cover available capacity, full capacity, duplicate requests, FIFO promotion, prerequisite failure, and invalid/repeated drops. Preserve starter concurrency/transaction patterns and add a focused concurrency test where practical. | Automated test suite; concurrency test when applicable. |
| AC7 | AI is used for at least one engineering activity. Record prompts, relevant response/summary, accepted/edited/rejected decisions, and verification. | `AI-USAGE.md` with actual evidence. |

### 2.2 Deliverables

- Runnable implementation of the scoped feature.
- Focused automated tests.
- Design specification (§13 of this plan) covering service boundary, relevant data/API design, invariants, waitlist promotion rule, concurrency/persistence approach, assumptions, and trade-offs.
- AI prompt and use record, including verification evidence.
- Brief setup, run, and test instructions.
- Concise limitations and follow-up risks.

### 2.3 In scope

- One course offering only.
- Enrollment, drop, waitlist, prerequisite eligibility, and FIFO promotion.
- A minimal service or CLI fallback if no starter is provided.
- A small API only if it fits the starter or helps expose the service without expanding the product.
- Automated tests and proportionate documentation.

### 2.4 Explicitly out of scope

Do not add these unless the supplied starter project already requires them:

- Frontend.
- Course catalog or multiple offerings.
- Payments.
- Identity-provider integrations.
- Multi-term registration.
- Full registration platform.
- Deployment infrastructure.
- A new database.
- Configurable policy engine.

### 2.5 Starter-project-first rule

Before creating or changing code:

1. Inspect the supplied repository and read its README/setup instructions.
2. Identify its language, framework, domain model, interfaces, persistence, transaction/locking strategy, and test conventions.
3. Reuse its data model and existing interfaces where practical.
4. Preserve its persistence and concurrency patterns.
5. Avoid replacing the starter architecture simply to use the preferred stack.

If no starter project is supplied, implement the smallest understandable service or CLI prototype with an in-memory store. State that in-memory data is lost when the process exits. Do not create a frontend or add a database merely for appearance.

---

## 3. Architecture and Technology Decisions

### 3.1 Core-first architecture

```text
REST API (RegistrationController) / tests
                 |
                 v
        RegistrationService        <- every rule, under one ReentrantLock
                 |
                 v
        InMemoryRepository         <- state only, no rules
```

The service is the single source of truth. The controller and the tests call the same service methods. Nothing else mutates the repository. The prerequisite rule lives in `Offering.missingPrerequisites(learner)`. Waitlist selection is part of `RegistrationService.drop`; there are no separate prerequisite or waitlist services. §13.1 gives each layer's responsibilities.

### 3.2 Technology

No starter project was supplied, so the stack was chosen for this prototype:

| Layer | Technology | Reason |
|---|---|---|
| Language | Java 21 | Records and switch expressions keep the model and result mapping small |
| Framework | Spring Boot 4.2.0 (`webmvc`, `validation`) | Thin HTTP boundary and request validation |
| Build | Maven wrapper (`mvnw`) | No global Maven install needed |
| Tests | JUnit 5, AssertJ, MockMvc | Service, controller and concurrency tests |
| Persistence | In-memory repository, seeded from `application.yml` | No database, as the assessment asks |

### 3.3 Repository structure

```text
course_enrollment/
├── src/main/java/com/example/courseenrollment/
│   ├── CourseEnrollmentApplication.java
│   ├── api/                 # RegistrationController, EnrollmentRequest, LearnerRequest
│   ├── config/              # RegistrationProperties, RegistrationConfig (seed data → repository)
│   ├── domain/              # Offering, Learner, result records and status enums
│   ├── repository/          # InMemoryRepository
│   └── service/             # RegistrationService
├── src/main/resources/application.yml
├── src/test/java/com/example/courseenrollment/
│   ├── CourseEnrollmentApplicationTests.java
│   ├── api/                 # RegistrationControllerTest
│   ├── domain/              # OfferingTest
│   └── service/             # Enrollment, drop, query and concurrency tests; RegistrationFixtures
├── docs/application-flow.svg   # animated flow diagram (README and §13)
├── AI-USAGE.md
├── IMPLEMENTATION-PLAN.md
├── README.md
├── pom.xml
└── mvnw, mvnw.cmd, .mvn/
```

---

## 4. Business Rules and Assumptions

The assessment specifically requires the prerequisite and waitlist assumptions to be stated, including what happens when an ineligible learner reaches the front of the queue. The following is the proposed policy. Check it against the starter's model and adjust only when the starter or assessment context requires it.

### 4.1 Prerequisite rule

- Eligibility is determined by the prerequisite information available in the starter model.
- A learner must satisfy all prerequisites defined for the offering.
- If no prerequisite data/model is supplied, define a minimal explicit rule and test it. Do not invent a large prerequisite subsystem.
- The core service makes the eligibility decision.
- Recheck eligibility when promoting from the waitlist because a learner's eligibility may have changed after joining.

### 4.2 Waitlist rule: FIFO among eligible learners

**Selected policy: skip an ineligible learner for the current promotion attempt, but retain that learner in the waitlist in the original relative position.**

When a seat becomes available:

1. Read the waitlist in its original queue order.
2. Examine entries from earliest to latest.
3. Re-evaluate each learner's prerequisite eligibility.
4. Skip an ineligible learner and leave that entry in the queue.
5. Promote the first eligible learner.
6. Remove the promoted learner from the waitlist.
7. Stop after one learner is promoted because one seat was opened.
8. If no eligible learner exists, leave the seat available and retain the ineligible entries.

This is FIFO among learners eligible at promotion time. It is not strict FIFO regardless of eligibility. Document this exact policy in the design specification (§13) and verify it in tests.

### 4.3 Duplicate and state rules

- A learner may be enrolled at most once in this offering.
- A learner may appear in the waitlist at most once.
- A learner cannot be enrolled and waitlisted simultaneously.
- An ineligible learner cannot be enrolled or newly added to the waitlist.
- A successful promotion removes the learner from the waitlist and adds exactly one enrollment.
- A failed drop must not alter capacity, enrollment, or queue order.
- Repeated enrollment/drop requests must return clear outcomes and must not corrupt state.

### 4.4 Stale waitlist entry assumption

A stale entry means the waitlist refers to a learner record that can no longer be found. The starter may already define how to handle this. If not, choose and document one deterministic behavior. Recommended for a small prototype: skip the stale entry during promotion and retain it for diagnosis rather than silently deleting data. Add a test if this case is represented in the model.

Do not allow this edge case to distract from the required assessment paths.

---

## 5. Domain Model, Repository, and Invariants

### 5.1 Minimal domain entities

No starter model was supplied, so the model is kept minimal:

**`Offering`** (record)
- `offeringId`
- `capacity` (≥ 0)
- `prerequisiteIds` (set)

**`Learner`** (record)
- `learnerId`
- `completedPrerequisiteIds` (set)

**Enrollments and waitlist**
- Held in `InMemoryRepository` as two ordered lists of learner IDs, with no separate entity records.
- Waitlist index 0 is the earliest entry. Queue order is insertion order; never sort it by learner ID.

### 5.2 Repository responsibilities

`InMemoryRepository` owns data access and mutation and keeps the interface small:

- Get offering: `findOffering`.
- Get or save a learner: `findLearner`, `saveLearner`.
- List enrolled learners: `enrolledLearnerIds`. It returns a copy.
- List the waitlist in queue order: `waitlistedLearnerIds`. It returns a copy.
- Add or remove an enrollment: `addEnrollment`, `removeEnrollment`.
- Add or remove a waitlist entry: `appendToWaitlist`, `removeFromWaitlist`.

The repository has no lock and no rules. `RegistrationService` provides atomicity (§13.8).

### 5.3 Invariants to assert and test

After every successful state-changing operation:

1. `0 <= enrolled_count <= capacity`.
2. A learner has no more than one enrollment in the offering.
3. A learner has no more than one waitlist entry in the offering.
4. Enrolled and waitlisted learner sets do not overlap.
5. Only eligible learners can be enrolled or promoted.
6. Waitlist order among remaining entries is preserved.
7. A successful drop reduces enrolled count by one before any promotion.
8. A promotion increases enrolled count by one and decreases waitlist count by one.
9. A failed/invalid drop changes no state.
10. No operation creates a negative available-seat count.

---

## 6. Build the Core Registration Engine

### Phase A0 — Inspect and baseline the starter

Tasks:

1. List the repository files and read the project README.
2. Identify entry points and how the project is run.
3. Locate the offering, learner, enrollment, and waitlist models.
4. Locate existing APIs or service interfaces.
5. Identify persistence and transaction/locking patterns.
6. Inspect current tests, fixtures, naming conventions, and test commands.
7. Run the existing test suite before making changes.
8. Record baseline failures separately from failures introduced by the implementation.

Output:
- Short notes in the design specification (§13) describing the existing structure and what was reused.
- A clear list of files expected to change.

**Gate A0:** The project builds/runs as supplied, or pre-existing failures are recorded. Do not start redesigning before understanding the starter.

### Phase A1 — Define result contracts and service boundary

Tasks:

1. Define explicit service outcomes for enrollment and drop.
2. Define the minimum domain inputs and outputs.
3. Keep API request records separate from core service logic.
4. Decide where validation occurs:
   - Basic shape/type validation at API boundary.
   - Existence, eligibility, duplicates, capacity, and queue rules in core services.
5. Make failure outcomes explicit rather than returning ambiguous booleans.

Enrollment outcomes (`EnrollmentStatus`):

- `ENROLLED`
- `WAITLISTED`
- `ALREADY_ENROLLED`
- `ALREADY_WAITLISTED`
- `PREREQUISITES_NOT_MET`
- `UNKNOWN_LEARNER`
- `UNKNOWN_OFFERING`
- `INVALID_REQUEST`

Drop outcomes (`DropStatus`):

- `DROPPED_AND_PROMOTED`
- `DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE`
- `NOT_ENROLLED`
- `UNKNOWN_LEARNER`
- `UNKNOWN_OFFERING`
- `INVALID_REQUEST`

**Gate A1:** Service contracts are understandable and independently testable without HTTP.

### Phase A2 — Implement prerequisite evaluation

Tasks:

1. Implement the stated prerequisite rule once, in `Offering.missingPrerequisites(learner)`.
2. Return a clear eligibility result, optionally including unmet prerequisites.
3. Ensure the rule is deterministic.
4. Add tests for eligible and ineligible learners.

**Gate A2:** Prerequisite tests pass.

### Phase A3 — Implement enrollment and waitlist insertion

Implement one state-changing enrollment operation with the following sequence, protected by the repository's transaction/lock strategy:

1. Validate offering and learner.
2. Check learner is not already enrolled.
3. Check learner is not already waitlisted.
4. Check prerequisite eligibility.
5. If ineligible, return a prerequisite failure without mutation.
6. If a seat is available, add one enrollment.
7. If full, add one waitlist entry.
8. Return the explicit result.

Important: decide the ordering of duplicate and eligibility checks and keep it consistent. For example, an already-enrolled learner should receive `ALREADY_ENROLLED` even if their prerequisite data later changes. Document the chosen precedence if it matters.

Tests to add now:

- Eligible learner with available capacity is enrolled.
- Eligible learner with full capacity is waitlisted.
- Repeated enrollment does not create a second enrollment.
- Repeated full-course request does not create a second waitlist entry.
- Ineligible learner is neither enrolled nor waitlisted.
- Unknown learner/offering returns a clear result and leaves state unchanged.

**Gate A3:** Enrollment and waitlist insertion tests pass.

### Phase A4 — Implement drop and FIFO promotion

Implement the drop operation as one atomic state transition:

1. Validate offering and learner.
2. Confirm learner is currently enrolled.
3. If not enrolled, return `NOT_ENROLLED` without mutation.
4. Remove the enrollment.
5. Examine waitlist entries in FIFO order.
6. Recheck prerequisite eligibility for each candidate.
7. Skip but retain ineligible candidates.
8. Promote the earliest eligible candidate.
9. Remove the promoted learner from the waitlist.
10. If no eligible candidate exists, leave the seat open.
11. Return the drop and promotion outcome.

Tests to add:

- Dropping an enrolled learner with an eligible waitlisted learner promotes that learner.
- With multiple eligible learners, the earliest eligible learner is promoted.
- An ineligible learner at the head is skipped and retained; the next eligible learner is promoted.
- If all waitlisted learners are ineligible, no one is promoted and the seat remains available.
- The promoted learner is removed from the waitlist.
- The dropped learner is no longer enrolled.
- Repeated drop returns `NOT_ENROLLED` and does not mutate state.
- Waitlist order among non-promoted learners remains unchanged.

**Gate A4:** Drop and promotion tests pass.

### Phase A5 — Protect atomicity and concurrency

Tasks:

1. Use the starter's existing transaction/locking pattern.
2. For an in-memory single-process implementation, protect each complete write operation with a lock.
3. Do not claim a process-local lock protects multiple server processes.
4. If database persistence exists, preserve its transaction model and use suitable uniqueness/locking constraints.
5. Add a focused concurrent last-seat test when the starter uses concurrent requests or the implementation supports them practically.

Concurrency test expectation:
- Start with one remaining seat.
- Submit two eligible enrollment attempts concurrently.
- Exactly one becomes enrolled.
- The other receives the full-course outcome (e.g. waitlisted, if that is the defined behavior).
- No over-capacity state or duplicate record is produced.

Also consider a concurrent drop/promotion test only if it fits the starter's existing concurrency model and timebox.

**Gate A5:** State invariants hold under the concurrency approach actually used. Document limitations honestly.

### Phase A6 — Add thin REST API boundary

Add only the smallest boundary the deliverable needs: a thin Spring MVC controller under `/api/v1`.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/offerings/{id}/enrollments` | Enroll or waitlist |
| `DELETE` | `/offerings/{id}/enrollments/{learnerId}` | Drop and attempt promotion |
| `GET` | `/offerings/{id}` | Capacity and enrollment summary |
| `GET` | `/offerings/{id}/waitlist` | Enrolled list and ordered waitlist |

§13.3 has the full endpoint list and the HTTP status for each result.

API boundary responsibilities:
- Parse and validate request shape.
- Call the core service.
- Map service outcomes to consistent HTTP responses.
- Avoid implementing business rules in route handlers.
- Never accept a client-provided capacity or arbitrary prerequisite decision as authoritative.

**Gate A6:** The API exercises the same tested core service. No duplicated business logic.

### Phase A7 — Verify the core against the assessment

Run the full test suite from a clean environment. Review the final diff and manually inspect each business rule.

**Release gate — all must be true:**

- [ ] Starter project was inspected and its conventions reused.
- [ ] Enrollment succeeds with available capacity for an eligible learner.
- [ ] Full offering waitlists an eligible learner once.
- [ ] Duplicate enrollment cannot create duplicate records.
- [ ] Duplicate waitlist request cannot create duplicate entries.
- [ ] Ineligible learner is not enrolled or waitlisted.
- [ ] Drop opens a seat.
- [ ] Earliest eligible waitlisted learner is promoted.
- [ ] Ineligible queue candidate follows the documented skip/retain policy.
- [ ] If no eligible candidate exists, no invalid promotion occurs.
- [ ] Invalid requests return clear results.
- [ ] Repeated/duplicate drops do not corrupt state.
- [ ] Invariants are asserted in tests.
- [ ] Starter concurrency/transaction approach is preserved.
- [ ] Concurrency test added where practical/applicable.
- [ ] README contains setup and test commands.
- [ ] The design specification (§13) documents service boundary, data/API, invariants, promotion, persistence/concurrency, assumptions, and trade-offs.
- [ ] `AI-USAGE.md` contains actual AI-use evidence and verification.
- [ ] Limitations and follow-up risks are documented.

---

## 7. Testing Strategy and Acceptance Matrix

### 7.1 Core test matrix

| Test ID | Scenario | Expected result | State assertion |
|---|---|---|---|
| T01 | Eligible learner; seat available | Enrolled | Count increases by one; no waitlist entry |
| T02 | Eligible learner; offering full | Waitlisted | Enrollment unchanged; one queue entry |
| T03 | Repeat enrollment for enrolled learner | Duplicate outcome | No duplicate enrollment |
| T04 | Repeat request for waitlisted learner | Duplicate outcome | One waitlist entry only |
| T05 | Learner does not meet prerequisites | Prerequisite failure | Neither enrolled nor waitlisted |
| T06 | Drop enrolled learner; eligible queue exists | Drop and promote | One seat is refilled; promoted learner removed from queue |
| T07 | Multiple eligible waitlisted learners | Earliest eligible promoted | FIFO order preserved |
| T08 | Ineligible learner at queue head; next learner eligible | Skip first, promote next | Ineligible entry retained |
| T09 | All waitlisted learners ineligible | Drop succeeds; no promotion | One seat remains open; queue retained |
| T10 | Drop learner not enrolled | `NOT_ENROLLED` | No state change |
| T11 | Repeat drop | `NOT_ENROLLED` | No negative count or duplicate promotion |
| T12 | Unknown learner | Clear not-found/validation outcome | No state change |
| T13 | Unknown offering | Clear not-found/validation outcome | No state change |
| T14 | Invalid request shape/identifier | Validation failure | No state change |
| T15 | Two requests for final seat concurrently | At most one enrollment | Capacity never exceeded |
| T16 | Stale waitlist record, if represented | Documented behavior | No invalid promotion or state corruption |

### 7.2 Testing layers

**Unit tests**
- Prerequisite service.
- Waitlist ordering and eligible-candidate selection.
- Enrollment service outcomes.
- Drop and promotion behavior.

**Integration tests**
- Full enrollment/drop workflows using the real repository implementation.
- API mapping, if an API is part of the project.
- Transaction/locking behavior where applicable.

### 7.3 Test quality rules

- Assert both the returned result and the resulting state.
- Test failure paths, not only happy paths.
- Use isolated fixtures so test order does not matter.
- Run the entire suite after each meaningful change.
- Record exact commands and actual outcomes in the README or submission notes.
- Do not mark a test as passed unless it was executed successfully.

---

## 8. AI-Assisted Engineering and Verification Record

The assessment requires evidence of actual AI use. Create `AI-USAGE.md` and update it while working. Do not fabricate prompts, responses, or test results after the fact.

### 8.1 Appropriate AI activities

Use AI for bounded engineering assistance, such as:

1. Understanding the starter structure and identifying relevant interfaces.
2. Reviewing the proposed state invariants and edge cases.
3. Suggesting a test matrix for FIFO promotion and duplicate handling.
4. Reviewing a small implementation diff for possible defects.

### 8.2 Required record format

For each meaningful AI-assisted activity, record:

| Field | What to record |
|---|---|
| Date/time | When the interaction occurred |
| Task | What engineering activity AI assisted with |
| Prompt | Actual prompt used, with secrets removed |
| AI response summary | Relevant suggestion or short excerpt |
| Decision | Accepted, edited, or rejected |
| Reason | Why the suggestion was or was not appropriate |
| Files/decisions affected | Exact files or design choices |
| Independent verification | Tests, code inspection, or manual checks performed |
| Evidence | Actual command and result, or test name and outcome |

### 8.3 Example entries — replace with actual work

The following are examples of the kind of record to create. They are not evidence that these prompts have already been run or that the suggested code has been accepted.

**Example task: test design**
- Prompt: “Review these course enrollment requirements and propose focused tests for duplicate enrollment, full capacity, prerequisite failure, and FIFO waitlist promotion. Do not assume behavior that is not specified; identify assumptions.”
- AI summary: “Suggested testing available capacity, full capacity, duplicate requests, eligibility failure, FIFO promotion, and repeated drops.”
- Decision: “Edited.”
- Reason: “Added an explicit test for an ineligible learner at the front of the queue because the assessment requires the skip/retain policy to be documented.”
- Verification: “Ran the relevant JUnit test class with `./mvnw test` and inspected enrollment and waitlist state after each operation.”
- Files: “`tests/...`, `IMPLEMENTATION-PLAN.md` §13.”

**Example task: implementation review**
- Prompt: “Review this drop-and-promotion method against these invariants. Look for partial state changes, duplicate promotion, incorrect queue order, and missing eligibility revalidation. Do not rewrite the whole service.”
- AI summary: “Identified possible mutation ordering and eligibility recheck concerns.”
- Decision: “Accepted one suggestion; rejected a broader refactor.”
- Verification: “Added/ran focused tests for ineligible head-of-queue and repeated drop.”
- Files: “`service/RegistrationService.java`, `service/RegistrationServiceDropTest.java`.”

### 8.4 Independent review checklist

Before accepting AI-generated code:

- [ ] Compare it with the actual starter model and interfaces.
- [ ] Check every state mutation and its ordering.
- [ ] Check capacity and duplicate invariants.
- [ ] Check prerequisite evaluation on both enrollment and promotion.
- [ ] Check the documented waitlist policy.
- [ ] Check error handling and invalid requests.
- [ ] Run focused tests.
- [ ] Run the full test suite.
- [ ] Review the final diff manually.
- [ ] Record what was changed, rejected, and why.

Never put credentials, API keys, access tokens, or unnecessary sensitive information into prompts or the submitted AI-use record.

---

## 9. Documentation and Submission Package

### 9.1 Design specification (§13)

Include:

1. Problem summary and scope.
2. Existing starter structure and reused interfaces.
3. Service boundary and responsibilities.
4. Relevant data model and API/CLI contracts.
5. Enrollment and capacity invariants.
6. Prerequisite assumption.
7. Exact waitlist rule: FIFO among eligible learners; skip but retain ineligible learners.
8. Drop-and-promotion sequence.
9. Persistence and concurrency approach.
10. Error/result behavior.
11. Key trade-offs and limitations.

Keep it proportionate to the feature.

### 9.2 `AI-USAGE.md`

Include actual prompts, relevant summaries/excerpts, accepted/edited/rejected decisions, affected files/decisions, and verification evidence. Do not include secrets. See Section 8.

### 9.3 `README.md`

Include:

- Project purpose and scope.
- Prerequisites and environment setup.
- Configuration: the seed data in `application.yml`. No secrets or environment file are needed.
- How to run the service.
- Example requests and responses.
- Exact test command(s).
- Current limitations.

Commands checked against this project (JDK 21 on `JAVA_HOME`):

```bash
./mvnw test              # full test suite
./mvnw spring-boot:run   # start the service on http://localhost:8080
```

Do not include commands that have not been checked against the actual project.

### 9.4 Final submission checklist

- [ ] Runnable code is included.
- [ ] Focused automated tests are included.
- [ ] All seven assessment acceptance criteria have evidence.
- [ ] Design specification is included.
- [ ] AI prompt/use record is included and truthful.
- [ ] Setup/run/test instructions are included.
- [ ] Limitations and follow-up risks are summarized.
- [ ] No secrets or credentials are committed.
- [ ] No out-of-scope frontend, catalog, payments, identity integrations, multi-term features, deployment, or new database were added without starter-project necessity.
- [ ] All deliverables are submitted together.

---

## 10. Risks, Trade-offs, and Limitations

| Risk / trade-off | Mitigation / disclosure |
|---|---|
| Starter model differs from the proposed model | Inspect first and adapt; do not force the proposed schema. |
| In-memory persistence loses state on restart | Accept only for the no-starter prototype; disclose in README and design. |
| Process-local lock does not coordinate multiple workers | Preserve starter transaction/locking approach; document single-process limitation if using an in-memory lock. |
| Eligibility may change while a learner waits | Recheck prerequisites during promotion. |
| Additional infrastructure may distract from assessment | Avoid new database, deployment, or frontend unless required by starter. |

### Known prototype limitations to state accurately

Depending on the actual implementation, document whether:

- Data is in memory and resets on restart.
- The implementation is single-process only.
- There is no production authentication/authorization integration.
- No production monitoring, deployment, or multi-offering behavior is included.

Do not claim production readiness unless those concerns are genuinely addressed.

---

## 11. Suggested Time Allocation

The assessment suggests a **7–8 hour** timebox. The core implementation and required deliverables take priority.

| Phase | Approximate time | Priority |
|---|---:|---|
| Inspect starter and baseline tests | 45 min | Mandatory |
| Define assumptions, contracts, and invariants | 30 min | Mandatory |
| Implement prerequisite/enrollment/waitlist | 90 min | Mandatory |
| Implement drop and FIFO promotion | 75 min | Mandatory |
| Add edge-case and applicable concurrency tests | 60 min | Mandatory |
| Write design, README, and AI-use record | 60 min | Mandatory |
| Run full verification and review diff | 30 min | Mandatory |

Adjust based on the starter complexity. Do not sacrifice required tests and documentation.

---

## 12. Definition of Done

The assignment's core is done when a reviewer can clone/open the supplied project, follow the README, run the service or CLI, execute the automated tests, and verify the documented enrollment, prerequisite, duplicate, drop, FIFO promotion, and invalid-request behavior.

The AI-assisted engineering evidence is done when the submitted record shows actual prompts and relevant AI contributions, clearly states what was accepted/edited/rejected, identifies the affected files or decisions, and demonstrates independent verification.

**Final priority order:**

1. Understand and preserve the starter project.
2. Implement the deterministic core.
3. Verify every assessment acceptance criterion.
4. Complete the design, AI-use, setup, and limitation documentation.

---

## 13. Design Specification (as implemented)

This section is the design specification deliverable (§2.2). It describes what was built; §3–§6 give the plan that led to it.

![Animated application flow: request path through controller, service (one lock) and repository; enroll checks and their HTTP results; drop with FIFO promotion that skips ineligible learners but keeps them](docs/application-flow.svg)

The diagram animates three things:
1. A request passing through the layers (§13.1).
2. The enrollment check order and its results (§13.3, §13.4).
3. A drop, where the waitlist scan skips an ineligible learner but keeps them, then promotes the first eligible one (§13.6).

If the viewer asks for reduced motion, the diagram is shown still.

### 13.1 Scope and boundary
This covers one offering, held in memory, built with Java 21 and Spring Boot 4.2.0. No starter project was supplied. The skeleton came from Spring Initializr (Maven wrapper, `webmvc` and `validation`); everything else was written from scratch. Source is under `src/main/java/com/example/courseenrollment/`.

| Layer | Class | Responsibility |
|---|---|---|
| Domain | `domain.Offering`, `domain.Learner` | Immutable records. `Offering.missingPrerequisites(learner)` is the only prerequisite rule. |
| Results | `EnrollmentStatus`, `DropStatus`, `QueryStatus`, `RegistrationState` + result records | Typed outcomes. Callers branch on the enum and never on the message text. |
| Repository | `repository.InMemoryRepository` | Holds state only. No lock and no rules. |
| Service | `service.RegistrationService` | Every business rule, run under one `ReentrantLock`. |
| HTTP | `api.RegistrationController` | Thin layer. It validates the request shape, calls the service and maps the result status to an HTTP status. |
| Config | `config.RegistrationProperties`, `RegistrationConfig` | Binds and validates the seed data from `application.yml` and builds the repository. |

Every change to registration state, including learner updates, goes through `RegistrationService`.

### 13.2 Model
- `Offering(offeringId, capacity, prerequisiteIds)` and `Learner(learnerId, completedPrerequisiteIds)`. Both are records that validate their input and copy their collections defensively.
- The repository keeps `enrolled` (a list) and `waitlist` (a list, index 0 = earliest). Reads return copies.
- Results are enums wrapped in records, for example `EnrollmentResult(status, message, waitlistPosition, missingPrerequisiteIds)`. Behavior never depends on message text.

### 13.3 API
Base path `/api/v1`. Every response body is the service's result record.

| Method & path | Service call | HTTP mapping |
|---|---|---|
| `POST /offerings/{id}/enrollments` `{"learnerId"}` | `enroll` | ENROLLED 201, WAITLISTED 202, ALREADY_* 409, PREREQUISITES_NOT_MET 422, UNKNOWN_* 404, INVALID_REQUEST 400 |
| `DELETE /offerings/{id}/enrollments/{learnerId}` | `drop` | DROPPED_* 200, NOT_ENROLLED 409, UNKNOWN_* 404, INVALID_REQUEST 400 |
| `GET /offerings/{id}` | `offeringSummary` | OK 200, UNKNOWN_* 404, INVALID_REQUEST 400 |
| `GET /offerings/{id}/waitlist` | `snapshot` (enrolled and waitlist, in order) | 200 / 404 |
| `GET /offerings/{id}/learners/{learnerId}/eligibility` | `checkEligibility` | as for summary |
| `GET /offerings/{id}/learners/{learnerId}/status` | `learnerStatus` | as for summary |
| `PUT /learners/{learnerId}` `{"completedPrerequisiteIds":[...]}` | `saveLearner` (demo support) | 204 |

A malformed body (missing or blank `learnerId`, invalid JSON) is rejected at the boundary with an RFC 9457 `ProblemDetail` 400. The service also validates its own inputs, so it does not rely on the HTTP layer for that.

### 13.4 Enrollment
Checks run in this order: valid input → known offering → known learner → already enrolled → already waitlisted → prerequisites → if a seat is free, enroll; otherwise append to the waitlist. The duplicate checks come before the prerequisite check, so an enrolled learner gets `ALREADY_ENROLLED` even if their data has changed since. Only the last step mutates state. A `WAITLISTED` result carries the learner's 1-based waitlist position.

### 13.5 Prerequisites
A learner is eligible iff the offering's prerequisites are a subset of the learner's completed set. The rule is checked on enrollment, again at promotion, and by the eligibility query. All three use the same method.

### 13.6 Drop and promotion
Validate the input and confirm the learner is enrolled. If not, return `NOT_ENROLLED` and change nothing. Remove the enrollment, then scan the waitlist from earliest to latest and promote the first eligible learner, removing only that entry. **Ineligible entries are skipped but kept, in their original relative order.** If nobody is eligible, the seat stays open (`DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE`). A waitlist entry whose learner no longer exists counts as ineligible: it is skipped and kept.

### 13.7 Read-only queries
Three methods on `RegistrationService`. Each takes the same lock and mutates nothing:
- `offeringSummary(offeringId)` returns `OfferingSummary`: capacity, enrolled count, seats available, waitlist count and prerequisite IDs. It holds counts only and never learner IDs, unlike `snapshot()`, which lists everyone and is meant for the demo API and tests.
- `checkEligibility(offeringId, learnerId)` returns `EligibilityResult`: whether the learner meets the prerequisites, and which ones are missing. It uses the same rule as enrollment and promotion.
- `learnerStatus(offeringId, learnerId)` returns `LearnerStatus`: `ENROLLED`, `WAITLISTED` (with the 1-based position) or `NOT_REGISTERED`.

All three return a `QueryStatus` (`OK`, `UNKNOWN_LEARNER`, `UNKNOWN_OFFERING` or `INVALID_REQUEST`). Tests: `RegistrationServiceQueryTest`.

### 13.8 Atomicity and concurrency
Every public service method runs under one `ReentrantLock` and validates before it mutates. Spring serves requests on several threads, so this lock is what keeps them consistent. The drop and its promotion happen in one critical section. The lock is process-local and does not coordinate multiple JVMs. The repository's write methods are public and unlocked, so a caller that uses the repository directly bypasses the lock; all registration changes must go through `RegistrationService`. Data is lost on restart and re-seeded from `application.yml`.

### 13.9 Invariants
Enrolled ≤ capacity. Neither list contains duplicates. The two lists are disjoint. Enrolled learners meet the prerequisites. The remaining waitlist order is preserved. `checkInvariants()` asserts these, and the tests call it after the state-changing scenarios.

### 13.10 Tests
| Test class | Covers |
|---|---|
| `domain.OfferingTest` | Prerequisite rule, input validation, defensive copies |
| `service.RegistrationServiceEnrollmentTest` | Seat available, full offering, duplicate enroll and waitlist, prerequisite failure, unknown or invalid input |
| `service.RegistrationServiceDropTest` | Promotion, FIFO order, skip-and-retain of ineligible and stale entries, no eligible candidate, repeated and invalid drops |
| `service.RegistrationServiceQueryTest` | Read-only queries; checks they mutate nothing |
| `service.RegistrationServiceConcurrencyTest` | 16 threads competing for the last seat, plus concurrent drop and re-enroll. Each runs 20 times |
| `api.RegistrationControllerTest` | HTTP mapping and request validation against the real service |

### 13.11 Assumptions / tradeoffs
- No starter project was supplied, so this is a from-scratch prototype. A thin REST API is the boundary instead of a CLI.
- There is one offering, configured at startup. The offering ID still appears in every path, and an unknown ID returns `UNKNOWN_OFFERING`.
- The waitlist capacity is unbounded. Waitlisted learners are not re-validated until promotion.
- `waitlistPosition` is returned for `WAITLISTED` only.
- If a learner's record is changed (through `PUT /learners`) while they are enrolled, they keep the seat. The "enrolled learners meet prerequisites" check in `checkInvariants()` holds for eligibility at enrollment time only.
- A learner removed from the repository while still enrolled cannot be dropped (`UNKNOWN_LEARNER`) and keeps the seat. Only the test helper `InMemoryRepository.removeLearner` can cause this; learner removal is not a supported operation.
- A waitlisted learner cannot leave the waitlist: `drop` returns `NOT_ENROLLED`. The spec defines no operation for leaving it, so none was added.
- Out of scope: persistence, authentication, multiple offerings and a UI. The `/waitlist` endpoint shows learner IDs to any caller. That is acceptable for a demo but needs authorization before real use.
