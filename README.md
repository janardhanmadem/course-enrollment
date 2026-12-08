# Course Registration & Waitlist (Spring Boot)

A small service for **one course offering**. It enrolls eligible learners while seats remain and waitlists them once the offering is full. It rejects duplicate requests. When an enrolled learner drops, it promotes the earliest waitlisted learner who is *currently* eligible. Ineligible waitlisted learners are skipped but keep their place.

- Design: [IMPLEMENTATION-PLAN.md §13](IMPLEMENTATION-PLAN.md#13-design-specification-as-implemented)
- AI usage record: [AI-USAGE.md](AI-USAGE.md)

## Requirements
- **JDK 21.** Point `JAVA_HOME` at it. You don't need Maven installed, because the bundled wrapper (`mvnw` / `mvnw.cmd`) downloads it.

## Build and test
```bash
# macOS / Linux / Git Bash
export JAVA_HOME=/path/to/jdk-21
./mvnw test

# Windows PowerShell
$env:JAVA_HOME = "C:\path\to\jdk-21"
.\mvnw.cmd test
```
Expected result: `Tests run: 80, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`. No network or external service is needed after the first dependency download.

## Run
```bash
./mvnw spring-boot:run
# or
./mvnw package -DskipTests && java -jar target/course-enrollment-0.0.1-SNAPSHOT.jar
```
The service listens on `http://localhost:8080`. On every start it is seeded from `src/main/resources/application.yml` with offering `CS101` (capacity 2, prerequisite `MATH100`). Learners `alice`, `bob`, `carol` and `erin` have completed `MATH100`; `dave` has not. **All state is in memory and is lost when the process stops.**

## Example session
```bash
B=http://localhost:8080/api/v1
curl -X POST $B/offerings/CS101/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"alice"}'   # 201 ENROLLED
curl -X POST $B/offerings/CS101/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"bob"}'     # 201 ENROLLED
curl -X POST $B/offerings/CS101/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"carol"}'   # 202 WAITLISTED, position 1
curl -X POST $B/offerings/CS101/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"dave"}'    # 422 PREREQUISITES_NOT_MET
curl -X DELETE $B/offerings/CS101/enrollments/alice                                                         # 200 DROPPED_AND_PROMOTED (carol)
curl -X DELETE $B/offerings/CS101/enrollments/alice                                                         # 409 NOT_ENROLLED
curl $B/offerings/CS101                  # capacity / counts summary
curl $B/offerings/CS101/waitlist         # enrolled and waitlist, in order
curl $B/offerings/CS101/learners/carol/status
curl $B/offerings/CS101/learners/dave/eligibility
curl -X PUT $B/learners/dave -H 'Content-Type: application/json' -d '{"completedPrerequisiteIds":["MATH100"]}'  # 204
```
[IMPLEMENTATION-PLAN.md §13.3](IMPLEMENTATION-PLAN.md#133-api) has the full endpoint list and the HTTP status for each result.

## Tests
| Test class | Covers |
|---|---|
| `domain.OfferingTest` | Prerequisite rule, input validation, defensive copies |
| `service.RegistrationServiceEnrollmentTest` | Seat available, full offering, duplicate enroll and waitlist, prerequisite failure, unknown or invalid input (T01–T05, T12–T14) |
| `service.RegistrationServiceDropTest` | Promotion, FIFO order, skip-and-retain of ineligible and stale entries, no eligible candidate, repeated and invalid drops (T06–T11, T16) |
| `service.RegistrationServiceQueryTest` | Read-only summary, eligibility and status queries; checks they mutate nothing |
| `service.RegistrationServiceConcurrencyTest` | 16 threads competing for the last seat, plus concurrent drop and re-enroll. Each runs 20 times (T15) |
| `api.RegistrationControllerTest` | HTTP mapping and request validation against the real service |

## Limitations
- In-memory and single-process only. The lock does not coordinate multiple instances.
- There is no authentication or authorization. Any caller can act for any learner and read the full roster.
- One offering, configured at startup. The waitlist size is unbounded, and a waitlisted learner cannot leave the waitlist.
- `PUT /learners/{id}` exists for demos, so eligibility changes can be exercised. It is not a learner-management API.

## Follow-up risks
| Risk | Why it matters | Suggested follow-up |
|---|---|---|
| The locking does not carry over to a database | Seat safety comes from one in-process `ReentrantLock`. With several instances, or a database behind them, two requests could both see a free seat. | Do each enroll/drop in one transaction that locks the offering row (`SELECT … FOR UPDATE`), and add unique constraints on (offering, learner) for enrollments and waitlist entries. |
| The repository can bypass the rules | `InMemoryRepository` write methods are public and unlocked. New code that calls them directly skips validation and the lock. | Reduce the repository's visibility, or keep writes behind the service as a review rule. |
| Ineligible and stale waitlist entries never leave | Skipped learners are kept, and no operation removes them. The waitlist can grow indefinitely, and every drop rescans it. | Add an explicit "leave waitlist" operation and a policy for removing long-ineligible or stale entries. |
| Waitlist position can mislead | `learnerStatus` reports the raw queue position. A learner at position 1 who is ineligible is skipped at every promotion. | Return eligibility alongside the position, or document that a position is not a promise. |
| An enrolled learner's eligibility is not re-checked | If an enrolled learner's prerequisites are removed (through `PUT /learners`), they keep the seat. | Decide the business policy (keep, or revoke and promote) before learner data can change in production. |
| Retried requests look like errors | A client that retries a successful enroll after a timeout gets `409 ALREADY_ENROLLED` instead of the original `201`. | Treat 409 "already" outcomes as success in clients, or support idempotency keys. |
| Promotion is silent | A promoted learner is enrolled without being told. They may miss the seat or assume they are still waiting. | Publish a promotion event or notification after the drop transaction commits. |
