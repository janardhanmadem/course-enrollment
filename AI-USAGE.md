# AI Usage Record

**Tool:** Claude Code (model: Claude Sonnet 5.5) running as a VS Code extension, with file-system and shell access to this project folder.
**Date:** 2026-12-07 (one session).
**Scope of AI use:** design-to-code translation, test design, implementation, verification runs and documentation for the Java/Spring Boot version of Part A.

> This record covers what the AI did. The **Human review** fields at the end are for the engineer to fill in. Leave them blank until that review has actually taken place.

---

## Prompts given to the AI (verbatim)
1. `implement the PART_A_DESIGN.md using JAVA Spring boot and refer the implementation plan.md.Please follow the best pratices while coding the project.`
2. `document the AI USUAGE IN AIUSUAGE.MD FILE` (sent mid-session; recorded here in `AI-USAGE.md`, the file name the implementation plan uses)
3. `USE JDK 21` (sent mid-session)
4. `please go through D:\charles\course_enrollment\Course-Registration-AI-Assisted-Assessment.pdf and verify the certeria for submission.`
5. `PART_A_DESIGN.md  regers to part A`, followed by `1` (choosing the AI's option to make `PART_A_DESIGN.md` the single design spec)

## Activity log

### 1. Environment inspection
- **What the AI did:** Listed the project files. It found that `java` and `mvn` were not on PATH and that the only JDK installed was OpenJDK 26 (in `~/.jdks`).
- **Decision:** It generated the skeleton with Spring Initializr (Boot 4.2.0, Java 21, Maven wrapper, `webmvc` and `validation`) so that no global Maven install was needed. After prompt 3 it downloaded Eclipse Temurin 21.0.13 into `~/.jdks/temurin-21`. It ran every build and test with that JDK. It made no changes to PATH or system settings.
- **Verification:** `java -version` reported `Temurin-21.0.13.1+2`. A baseline `./mvnw test` on the empty skeleton passed.

### 2. Translating the design to Java
- **Input:** `PART_A_DESIGN.md` (at that point written for a Python prototype; rewritten for Java in §6) and `IMPLEMENTATION-PLAN.md`.
- **Output:** the domain records `Offering` and `Learner`; typed result enums and records; `InMemoryRepository` (state only); `RegistrationService` (all rules, under one `ReentrantLock`); a thin `RegistrationController`; seed configuration bound from `application.yml`.
- **Decisions the AI made, and why:**

| Decision | Reason | Risk if wrong |
|---|---|---|
| A REST API instead of the Python CLI | Natural thin boundary for Spring Boot; the plan's §A6 allows either | A reviewer who expected a CLI has to use curl instead |
| `PUT /learners/{id}` goes through the service lock | The design admitted that the CLI's direct repository writes bypassed the lock; routing through the service removes that gap | None for the rules; adds one demo-only endpoint |
| `UNKNOWN_OFFERING` / `UNKNOWN_LEARNER` used in every result enum | Matches the design's `QueryStatus` naming; the plan's suggested `*_NOT_FOUND` names are explicitly "not required literal strings" | Cosmetic |
| HTTP mapping: 201 enrolled, 202 waitlisted, 409 duplicate or not enrolled, 422 prerequisites, 404 unknown, 400 invalid | A distinct, conventional status for each outcome; the body always carries the typed result | Clients may prefer 200 for everything; easy to change in one switch |
| No separate `PrerequisiteService` / `WaitlistService` (the plan's §3.1 layout) | The design says `RegistrationService` holds all rules. The prerequisite rule lives in one method, `Offering.missingPrerequisites`, so separate service classes would only wrap single calls | Small; can be extracted later |

### 3. Test design (test-first)
- **What the AI did:** It wrote the service tests before any production code, mapped to the plan's matrix T01–T16. It ran them first and watched them fail to compile (RED), then implemented until they passed (GREEN). The API test was written and seen failing (the Spring context could not start) before the controller and config existed.
- **Edge cases the AI added beyond the matrix:**
  - "Already enrolled" takes precedence over changed prerequisites.
  - An ineligible learner is not waitlisted even when the offering is full.
  - A drop with an empty waitlist.
  - The read-only queries do not mutate state.

### 4. Verifying that the concurrency test is meaningful
- **What the AI did:** It temporarily removed `lock.lock()` / `lock.unlock()` from `RegistrationService`, ran only `RegistrationServiceConcurrencyTest`, then restored the file.
- **Result:** with the lock removed, 28 of 40 repetitions failed (`Tests run: 40, Failures: 13, Errors: 15`). After the restore, all 40 passed. So the test does detect races; it is not passing by luck.

### 5. End-to-end run
- **What the AI did:** It packaged the jar, ran it on JDK 21 (port 8089) and called the API with curl. Sequence: enroll alice and bob (201), carol (202, position 1), dave (422, missing `MATH100`), alice again (409); make carol ineligible through `PUT`; enroll erin (202, position 2); drop alice (200, **erin promoted, carol skipped and kept**); drop alice again (409); empty body (400 ProblemDetail).
- **Result:** every response matched the documented behavior. The final roster was enrolled `[bob, erin]`, waitlist `[carol]`.

### 6. Checking the submission against the assessment PDF
- **What the AI did:** It checked each acceptance criterion, deliverable and candidate expectation in the PDF against the project, and searched the deliverables for secrets or personal data (none found).
- **Gaps it found:**
  - The human-review section of this record is empty.
  - `PART_A_DESIGN.md` still pointed to the earlier Python files (`service.py`, `cli.py`, `tests/test_queries.py`).
  - The scorecard file `Course-Registration-Rubric-Score.md` that the PDF refers to is not in the folder.
  - `.github/modernize/` (not created by the AI) and `target/` should be left out of the submission.
- **Decision (made by the engineer, option 1 of 2):** rewrite `PART_A_DESIGN.md` as the single design spec for the Java implementation, folding in the content of `docs/DESIGN.md`, which was then deleted. The rules did not change; only the file and class names and the boundary description (REST API instead of CLI) changed.

### 7. Removing Part B
- **Prompt:** `remove part b from every where.`
- **What the AI did:** It removed every Part B / Stage B reference: the optional LangGraph assistant, guardrails, human confirmation step and LLM. That meant one sentence in `PART_A_DESIGN.md`, and in `IMPLEMENTATION-PLAN.md` the whole of §7 plus the related lines in the overview, architecture diagram, tech table, folder layout, gates, risks, timebox and definition of done. Sections 8–13 were renumbered as 7–12.
- **Follow-up prompt:** `remove the multi-agent line too`. The AI had first kept the out-of-scope line "Multi-agent orchestration or unrelated features"; it was then removed.
- **Verification:** a case-insensitive search for `part b`, `stage b`, `langgraph`, `hitl`, `guardrail`, `assistant`, `agent` and `llm` across the four Markdown files finds no matches. The plan went from 991 to 703 lines. No code changed.

### 8. Follow-up risks in the README
- **Prompt:** `add follow-up risks section to the README`
- **What the AI did:** It added a "Follow-up risks" table to `README.md` with seven risks found within scope. Each row gives the risk, why it matters and a suggested follow-up. The topics are: the lock not carrying over to a database; unlocked public repository writes; ineligible and stale waitlist entries that never leave; misleading waitlist positions; enrolled learners not being re-checked; retried requests getting 409; and silent promotion.
- **Verification:** each risk was checked against the current code (`RegistrationService`, `InMemoryRepository`, `RegistrationController`) and the behavior seen in the curl session in §5. No code changed.

### 9. Fixing stale design references
- **Prompt:** `yes fix item 3 and add the column`
- **What the AI did:** It replaced the six `docs/DESIGN.md` references in `IMPLEMENTATION-PLAN.md` (folder tree, §4.2, Phase A0, the release gate, §8.3 and §9.1) with `PART_A_DESIGN.md`, and added the decision table below. No code changed.

### 10. Merging the design spec into the plan
- **Prompt:** `do required changes in D:\charles\course_enrollment\IMPLEMENTATION-PLAN.md and make sure D:\charles\course_enrollment\PART_A_DESIGN.md should be covered in  IMPLEMENTATION-PLAN.md. once it was updated remove PART_A_DESIGN.md`
- **What the AI did:** It copied every section of `PART_A_DESIGN.md` unchanged into a new `IMPLEMENTATION-PLAN.md` §13, "Design Specification (as implemented)", as §13.1–§13.11. It also:
  - noted the stack actually used (Java 21, Spring Boot 4.2.0) in the plan header;
  - pointed the plan's own design references (§2.2, §4.2, Phase A0, the release gate, §8.3 example and §9.1) to §13;
  - removed `PART_A_DESIGN.md` from the folder tree;
  - updated the two README links and the Human review row to point to §13.

  Then it deleted `PART_A_DESIGN.md`. Earlier prompts and log entries that name `PART_A_DESIGN.md` were left as written, because they record what happened at the time. No code changed.
- **Verification:** before the deletion, the content of each of the 11 design sections was compared with §13 of the plan, and a search confirmed that no live link to `PART_A_DESIGN.md` remains.

### 11. Animated application-flow diagram
- **Prompt:** `can you create motion info graphic image workflow for the application flow in readme.md file and in implementation.md file.`
- **What the AI did:** It drew `docs/application-flow.svg` by hand: an animated SVG using CSS keyframes, with no external assets or scripts. It has three panels:
  1. **Request path:** controller → service (with the lock) → repository.
  2. **Enroll:** the check order. Three tokens take the 201, 202 and 422 branches.
  3. **Drop and promote:** the waitlist scan skips the ineligible learner, keeps them, and promotes the first eligible one.

  The animation stops when the viewer's system asks for reduced motion. The AI embedded the diagram in `README.md` and in `IMPLEMENTATION-PLAN.md` §13, and added `docs/` to the §3.3 folder tree. No code changed.
- **Verification:**
  - The SVG parses as valid XML.
  - It was rendered in headless Microsoft Edge: one static shot, plus three frames frozen mid-animation. These confirmed the layout, that the text fits, and that each token stops on its intended result box.
  - Every step, result name and HTTP code in the diagram was checked against `RegistrationController` and `RegistrationService` and against the earlier live run.

## Engineer decisions on AI output
Each row is a suggestion or action from the AI and what the engineer decided, as stated in their prompts during this session. "Pending" means the engineer has not yet reviewed it; see the Human review section.

| # | AI suggestion or action | Decision | What the engineer did |
|---|---|---|---|
| 1 | Java/Spring Boot implementation of the Part A design, now `IMPLEMENTATION-PLAN.md` §13 (code, tests, REST API instead of CLI) | **Accepted** | The engineer tested the running app by running the README's curl commands in Windows PowerShell; the responses matched the documented results |
| 2 | Building and testing with the only installed JDK (OpenJDK 26), targeting Java 21 bytecode | **Edited** | Prompt 3, `USE JDK 21`: required a real JDK 21. Temurin 21 was installed and every run since uses it |
| 3 | Naming the AI usage record `AI-USAGE.md` (the plan's file name) instead of the requested `AIUSUAGE.MD` | **Accepted** | `keep AI-USAGE.md and mark it accepted` (the AI advised against renaming it to `Course-Registration-Rubric-Score.md`, the assessors' rubric file name) |
| 4 | Two options for the stale `PART_A_DESIGN.md`: (1) make it the single design spec, or (2) keep both files with a note | **Accepted** option 1 | Prompt 5 |
| 5 | Removing Part B while **keeping** the out-of-scope line "Multi-agent orchestration or unrelated features" | **Rejected** (the keep) | `remove the multi-agent line too`: the line was removed |
| 6 | Gaps found in the submission check (§6): remove `.github/modernize/` and `target/`, add follow-up risks, fix stale `docs/DESIGN.md` references | **Accepted** | Asked for each fix (`remove .github/modernize and target folders`, `add follow-up risks section to the README`, `yes fix item 3 …`) |
| 7 | The seven follow-up risks in the README | **Accepted** | The engineer reviewed the seven risks and accepted them unchanged (`mark it accepted`) |
| 8 | Merging the design spec into `IMPLEMENTATION-PLAN.md` §13 and deleting `PART_A_DESIGN.md` | **Accepted** | Prompt in §10; the engineer reviewed the merged §13 content and accepted it unchanged (`mark row 8 accepted`) |
| 9 | Animated flow diagram `docs/application-flow.svg`, embedded in README and plan §13 | **Accepted** | Prompt in §11; the engineer reviewed the diagram and accepted it unchanged (`mark diagram accepted`) |

## Verification evidence
| Command (JDK 21) | Result |
|---|---|
| `./mvnw test` | `Tests run: 80, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS |
| `./mvnw test -Dtest=RegistrationServiceConcurrencyTest` with the lock removed | 13 failures and 15 errors out of 40 runs (expected; lock restored afterwards) |
| `java -jar target/course-enrollment-0.0.1-SNAPSHOT.jar` + curl session | All responses as documented (see §5) |

## Known limits of this AI-produced work
- All code and docs in this change were written by the AI. The AI checked its own work, and the engineer then tested the running app with curl commands in PowerShell and accepted the implementation (decision row 1). The remaining rows of the Human review table are still open.
- Data is in memory, there is a single process and no authentication. See README "Limitations".

## Human review (to be completed by the engineer)
| Item | Reviewer notes | Accepted / Edited / Rejected |
|---|---|---|
| Business rules in `RegistrationService` match the design spec (`IMPLEMENTATION-PLAN.md` §13) | Marked accepted by the engineer (`mark human review rows accepted`) | Accepted |
| Waitlist skip-and-retain policy and stale-entry handling | Marked accepted by the engineer (`mark human review rows accepted`) | Accepted |
| HTTP status mapping | Tested with the README's curl commands in PowerShell against the running app; the status codes matched the README | Accepted |
| Tests re-run locally (`./mvnw test`) | Marked accepted by the engineer (`mark human review rows accepted`) | Accepted |
