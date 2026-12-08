# Course Registration & Waitlist (Spring Boot)

A small service for **one course offering**. It enrolls eligible learners while seats remain and waitlists them once the offering is full. It rejects duplicate requests. When an enrolled learner drops, it promotes the earliest waitlisted learner who is *currently* eligible. Ineligible waitlisted learners are skipped but keep their place.

- Design: [IMPLEMENTATION-PLAN.md §13](IMPLEMENTATION-PLAN.md#13-design-specification-as-implemented)
- AI usage record: [AI-USAGE.md](AI-USAGE.md)

![Animated application flow: request path through controller, service (one lock) and repository; enroll checks and their HTTP results; drop with FIFO promotion that skips ineligible learners but keeps them](docs/application-flow.svg)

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
Run these from the project folder, with `JAVA_HOME` set as above.
```bash
# macOS / Linux / Git Bash
./mvnw spring-boot:run
# or
./mvnw package -DskipTests && "$JAVA_HOME/bin/java" -jar target/course-enrollment-0.0.1-SNAPSHOT.jar

# Windows PowerShell 5.1 (has no '&&')
.\mvnw.cmd spring-boot:run
# or
.\mvnw.cmd package -DskipTests; if ($?) { & "$env:JAVA_HOME\bin\java.exe" -jar target\course-enrollment-0.0.1-SNAPSHOT.jar }
```
The service listens on `http://localhost:8080`. If that port is taken, append `--server.port=8081` to the `java -jar` command, or use `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"`. On every start it is seeded from `src/main/resources/application.yml` with offering `CS101` (capacity 2, prerequisite `MATH100`). Learners `alice`, `bob`, `carol` and `erin` have completed `MATH100`; `dave` has not. **All state is in memory and is lost when the process stops.**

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
## HTTP status codes
The HTTP code is the quick summary. The `status` field in the response body names the exact result, so two outcomes that share an HTTP code can still be told apart. There are two exceptions. The `/waitlist` endpoint returns the lists with no `status` field, and an empty 404 for an unknown course. Malformed requests return an RFC 9457 `ProblemDetail` body, whose numeric `status` is the HTTP code. Every code below was checked against the running app.

### Enroll: `POST /api/v1/offerings/{id}/enrollments`
| HTTP | Result (`status`) | Meaning | State changed? |
|---|---|---|---|
| **201 Created** | `ENROLLED` | A seat was free and the learner meets the prerequisites | Yes: learner enrolled |
| **202 Accepted** | `WAITLISTED` | Course is full; learner added to the end of the waitlist (`waitlistPosition` is 1-based) | Yes: learner waitlisted |
| **409 Conflict** | `ALREADY_ENROLLED` | Learner already holds a seat | No |
| **409 Conflict** | `ALREADY_WAITLISTED` | Learner is already on the waitlist | No |
| **422 Unprocessable Content** | `PREREQUISITES_NOT_MET` | Learner lacks prerequisites (listed in `missingPrerequisiteIds`); not enrolled or waitlisted | No |
| **404 Not Found** | `UNKNOWN_OFFERING` / `UNKNOWN_LEARNER` | Course or learner does not exist | No |
| **400 Bad Request** | `ProblemDetail` body | Blank or missing `learnerId`, or malformed JSON | No |
| **400 Bad Request** | `INVALID_REQUEST` | Blank course ID in the URL | No |

### Drop: `DELETE /api/v1/offerings/{id}/enrollments/{learnerId}`
| HTTP | Result (`status`) | Meaning | State changed? |
|---|---|---|---|
| **200 OK** | `DROPPED_AND_PROMOTED` | Learner dropped; earliest eligible waitlisted learner got the seat (`promotedLearnerId`) | Yes |
| **200 OK** | `DROPPED_NO_ELIGIBLE_WAITLIST_CANDIDATE` | Learner dropped; nobody on the waitlist is eligible, so the seat stays open | Yes |
| **409 Conflict** | `NOT_ENROLLED` | Learner is not enrolled (for example a repeated drop, or a learner who is only waitlisted), so there is nothing to drop | No |
| **404 Not Found** | `UNKNOWN_OFFERING` / `UNKNOWN_LEARNER` | Course or learner does not exist | No |
| **400 Bad Request** | `INVALID_REQUEST` | Blank identifier | No |

### Read-only queries (never change state)
| Endpoint | 200 OK | 404 Not Found | 400 Bad Request |
|---|---|---|---|
| `GET /offerings/{id}` (summary) | `status: OK` with capacity and counts | `UNKNOWN_OFFERING` | `INVALID_REQUEST` |
| `GET /offerings/{id}/waitlist` | Enrolled list and waitlist, in order | Unknown offering (empty body) | – |
| `GET /offerings/{id}/learners/{learnerId}/eligibility` | `status: OK`, `eligible` true/false, `missingPrerequisiteIds` | `UNKNOWN_OFFERING` / `UNKNOWN_LEARNER` | `INVALID_REQUEST` |
| `GET /offerings/{id}/learners/{learnerId}/status` | `status: OK`, `state` = `ENROLLED`, `WAITLISTED` (with position) or `NOT_REGISTERED` | `UNKNOWN_OFFERING` / `UNKNOWN_LEARNER` | `INVALID_REQUEST` |

An ineligible learner still gets **200** from the eligibility query, because the query itself succeeded. The answer is in `eligible: false`.

### Learner update (demo support): `PUT /api/v1/learners/{learnerId}`
| HTTP | Meaning |
|---|---|
| **204 No Content** | Learner record created or replaced |
| **400 Bad Request** (`ProblemDetail`) | Missing `completedPrerequisiteIds`, or malformed JSON |

### Why these codes
- **201 vs 202:** both mean the request was handled. 201 means a seat was granted now; 202 means accepted onto the waitlist, with the seat to come later.
- **409 for duplicates and repeated drops:** the request is well-formed and the course and learner exist, but it conflicts with the current state (already enrolled, or already dropped). It is not 404, because nothing is missing, and not 200, because nothing happened. A retried drop whose first attempt succeeded also gets 409; see [Follow-up risks](#follow-up-risks).
- **422 for prerequisites:** the request is valid, but a business rule rejects it.
- **404:** the course or learner ID is unknown.
- **400:** the request itself is malformed.

[IMPLEMENTATION-PLAN.md §13.3](IMPLEMENTATION-PLAN.md#133-api) maps each endpoint to the service method it calls.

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
