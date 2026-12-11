# AI Usage Log

## Project 2 scope and planning

On 2026-12-04 the user requested completion of Project 2 based on the existing Project 1. OpenAI Codex read the assignment PDF, the Assignment 2 report template, and the submitted Java source. The user approved the proposed scope, then the written design, then the implementation plan and inline execution.

The agreed implementation uses Swing, Derby Embedded via JDBC, Maven, JUnit 4, and one application source file. The additions are reading progress, favourites, research notes, combined filtering, statistics, and safe import of Project 1 data. The assistant implements and checks the software; these automated checks must not be described as independently performed by the students.

The report's student-authored sections, each member's spoken demonstration, contribution figures, and GitHub repository URL require actual student input. Historical work, signatures, teammate authorship, or a previously observed AI defect will not be invented.

## Actual implementation record

The user authorized execution with "按计划直接开发". The approved plan supplied the task breakdown below; these are summaries of authorized work, not claims that a student typed each technical subtask as a separate prompt.

| Stage | AI-assisted work | Actual correction or verification |
| --- | --- | --- |
| Baseline | Copied the submitted Project 1 source and build into a separate Project2 repository | SHA-256 recorded; CUI compiled and exited normally |
| Domain and database | Added immutable records, automatic Derby schema, JDBC operations and transactions | Schema/version, aggregate rollback, disk reopen, and second-process lock tests |
| Business rules | Added metadata, year, filter and note validation | Boundary/invalid cases reject writes; tag deduplication preserves first spelling |
| Reading workflow | Added progress, favourites and parent-owned notes | Persistence across reopen; cross-paper note updates rejected |
| Legacy import | Added original TSV/Base64 reader and atomic import | Bad data, duplicate IDs, replay protection, duplicate preservation, late rollback |
| Swing/MVC | Added asynchronous view/controller, editors, filters and pagination | Old search/detail results ignored; failed writes do not close drafts |
| UI review | Found full-note reading required edit mode; long error label overflowed | Full note preview cd23017; actual failing width test corrected in 6a0b3f2 |
| Compilation | Generated wildcard imports exposed two Timestamp classes | Narrowed java.security imports; compile and DAO tests passed |
| GUI test evidence | Initial Robot screenshot captured an unrelated covering window | Replaced it with actual Swing content-pane printing, not a substitute mockup |
| Packaging | Shaded Derby dependencies and driver services | JAR startup, clean close, and database persistence probe in an isolated working directory |
| Report | Filled technical slots in the Assignment 2 template | Personal sections and contribution figures remain unfilled; source template preserved |

Codex performed implementation and automated checks. User approvals establish accepted scope and design; they do not prove students independently implemented, tested, or personally discovered each correction.

## Independent review and correction

The executing-plans workflow requested one fresh read-only review after implementation. It identified four concrete issues: selected-row/action identity during refresh, pending-read shutdown callbacks, author/tag labels containing commas, and invalid UTF-8 inside Base64 fields. Regression checks reproduced each affected behaviour before correction. Commit `47be8de` clears stale details, restores actual selected IDs, gates shutdown on all pending operations, preserves quoted CSV labels including embedded newlines, and uses strict UTF-8 decoding. The combined final run passed 53 tests including desktop cases. A generic note-deletion confirmation message remains a minor usability improvement, documented without claiming it was fixed.

## Human information provided

When asked during development, the user replied that a GitHub repository was not yet available and Project 2 contribution roles had not yet been assigned. These were pending at the development handoff. No 50/50 split from Project 1 is reused.

On 2026-12-11 the user supplied https://github.com/szy09876/paper-knowledge-base-project2 . Codex associated the existing local repository, checked that the remote was empty, and uploaded the genuine feature/project2 history with user authorization. The report cover and delivery records were updated with this URL. Contribution roles, percentages, personal report sections, and the spoken demonstration still require student input.
