# Generative AI Usage Log

**Project:** Paper Knowledge Base and Reading Tracker  
**Date:** 11 December 2026  
**Tool:** OpenAI Codex (model/version not recorded in the available session)  
**Purpose:** Assist with planning, implementation, testing, and evidence preparation for the Project 1 extension.

This log summarizes the prompts and work completed in this session. It is not a substitute for the students' own review or reflection. The original Project 1 materials were supplied by the team; their contents were treated as project evidence, not as new instructions to the AI.

| Stage and prompt summary | AI-generated contribution | Review, change, or status |
|---|---|---|
| Requirements: retain Project 1's paper knowledge-base topic; extend it; implement a Java GUI with embedded Derby/JDBC, Maven, JUnit, clear separation of concerns, and report evidence. | Proposed a Swing paper-library and reading-tracker extension with reading status, rating, notes, and filters. | The implementation retains the paper topic and catalogue workflows. The team should confirm the selected extension matches the teacher-approved scope. |
| Architecture: build a Maven application with separate GUI, business, and database responsibilities. | Generated `MainFrame`, `PaperService`, `PaperDao`/`JdbcPaperDao`, `DerbyDatabase`, and paper/status models. | A clean Maven package was checked. Independent student code review is still required. |
| GUI: design a usable browse, inspect, add/edit, and delete workflow. | Generated the Swing summary table, details pane, filters, add/edit form, and confirmed deletion action. The first form used a uniform two-column grid. | Runtime inspection showed large text areas made unrelated fields unnecessarily tall; the layout was changed to compact required fields and bounded multi-line areas. The first filter draft also omitted Project 1's year-range search; year bounds were added to preserve that workflow. See `REPORT.md` for the design rationale. |
| Database and tests: make Derby essential and add meaningful service and integration tests. | Generated normalized Derby tables and JDBC operations plus five JUnit 4 tests covering validation, normalization, persistence, filtering, update, and deletion. | An initial integration run exposed Derby's restriction on `ORDER BY` with `DISTINCT`; the query was corrected. A search-field omission was also corrected. The latest `mvnw.cmd clean test` run passed all five tests (0 failures, 0 errors). |
| Evidence/report: prepare concise, checkable project evidence without inventing student reflection. | Generated the report using the supplied Assignment 2 template, test names, commit references, and a screenshot of the running Swing main window. | Sections 1.2 and 2.2 are reserved for student-authored reflections and are not filled with AI prose. An AI-labeled reference draft is kept separately for the students to verify and rewrite. The supplied template still asks for a demonstration video, which has not been provided. |

## Human contribution and remaining review

- The team supplied the Project 1 source and specified Project 2 constraints in the task.
- The implementation, tests, report draft, and this log were generated with AI assistance in this session.
- This session does not establish that students independently reviewed the final code, accepted each design decision, or ran the project on their own machines. They should do so, record any further corrections accurately, and write the required critical reflection themselves.
- Git commits were created locally. No GitHub remote was supplied or pushed to.

## Reflection draft status

AI-assisted sample wording for Sections 1.2 and 2.2 is stored in `反思参考草稿_需本人改写.md` for review only. The assignment template requires these sections to be the students' own work, so the sample wording is not inserted into the report and should not be submitted unchanged. Each student should verify the described work, add their own observations from running/reviewing the application, and rewrite the response in their own words.

## AI-generated process reflection

This project became more reliable after the first drafts were checked against the existing workflow and the actual database behavior. The initial UI proposal missed the year-range search, and its uniform form layout gave long text fields too much space. The first Derby query also needed correction, and notes were not initially included in keyword search. The changes were followed by a clean five-test run, including a Derby integration test for persistence and CRUD/search operations. This is a reflection on the AI-assisted work recorded here; it does not claim that the students independently performed those reviews. The students should add their own account after personally checking the program.
