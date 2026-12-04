# Project 2 Design Specification

Date: 2026-12-04

Status: The user approved the proposed feature scope and technology approach, then approved this written specification on 2026-12-04. Implementation planning is authorized. Product implementation has not started.

## 1. Outcome and sources

Extend the completed Project 1 Paper Knowledge Base Management System into a Java desktop application that supports an individual's research reading workflow. Preserve paper metadata management and add database-backed reading status, favourites, notes, filtering, and statistics. Deliver a runnable Maven project, meaningful JUnit 4 tests, genuine Git history, English documentation, and the technical submission materials.

Requirements sources read for this design:

- `C:/Users/74319/Downloads/Projects1and2 (1).pdf`, Project 2 requirements and submission rules, pages 7-13.
- `C:/Users/74319/Downloads/Assignment2_Report_Template_CJLU2026 FINAL.docx`.
- The submitted Project 1 source: `../outputs/P24_26366330_26375893/PaperKnowledgeBase/src/main/java/Main.java`, relative to the Project2 directory.
- The user's confirmed scope in this conversation: Swing, Derby Embedded, JDBC, Maven, JUnit 4, reading status, favourites, notes, statistics, and Project 1 data import.

The user previously requested a single application source file and English output. Both preferences continue. Source comments, UI copy, README, technical report content, and AI usage records will be in English. Tests remain separate source files.

The original Project 1 submission and the dirty Project 1 worktree are preserved. Project 2 is developed in its own directory, with its own `.git` directory. Its history must identify the exact Project 1 snapshot used and record subsequent work at actual development times.

## 2. Requirements interpretation

| Requirement | Design response | Evidence to retain |
| --- | --- | --- |
| Same project topic and significant extension | Paper knowledge base with a GUI, relational persistence, and reading workflow | Baseline comparison and final screenshots |
| Java GUI | Swing desktop application with list, details, and editing flows | GUI run and screenshots |
| Derby Embedded and JDBC | Local embedded database, created automatically, accessed through a DAO | Database tests and source |
| Layered architecture and suitable patterns | MVC responsibilities, DAO contract, Swing table model notifications | Architecture diagram and actual methods |
| More than three distinct database reads and writes for the highest database band | List/detail/search/statistics reads; add/edit/delete/status/favourite/note/import writes | GUI actions, DAO methods, database tests |
| JUnit 4, at least five meaningful cases | At least fifteen cases across database and business behaviour | Maven Surefire reports |
| Version control | Include `.git`; commit completed development increments and actual corrections | `git log` with actual dates and authors |
| Pair work | Preserve group 24 and student IDs 26366330 and 26375893 as supplied in Project 1 | User-confirmed contribution data and actual GitHub URL |
| AI evidence | Record actual prompts, outputs, review decisions, failures, corrections, and checks | AI usage log and linked commits/tests |
| Submission | One ZIP containing the Maven project including `.git`, report, and demonstration | Archive manifest |

The PDF requires a video within five minutes. The newer report template allows ten minutes and requires every member to speak, plus an AI defect example showing its commit and test. Plan a video within five minutes that covers all four template items and includes both members' spoken contributions. This satisfies both duration limits. The Project 1 silent video does not demonstrate the Project 2 GUI or meet this template's speaking requirement.

Template sections 1.2 and 2.2 explicitly require student-authored text with no AI generation or polishing. Prepare factual evidence for these sections, but leave their personal explanations for the students. Do not copy Project 1 reflections or signatures into Project 2.

## 3. Scope and limits

### 3.1 Required workflows

1. Launch the application into a useful library screen, including when no data exists.
2. Add a paper with title, ordered authors, publication year, journal, abstract, and tags.
3. Browse a paginated library; select a paper to see all metadata and reading information.
4. Search title/abstract keywords, authors, publication year or inclusive year range, and exact tags; combine these with reading status and favourite filters.
5. Edit a selected paper using a prefilled form; validate before saving; support cancelling without writes.
6. Delete a selected paper after confirming its identity; cancel safely.
7. Set reading status to `Unread`, `Reading`, or `Read` and toggle its favourite flag.
8. Create, edit, and delete timestamped reading notes attached to a paper.
9. View counts of total papers, each reading status, and favourites, reflecting committed database state.
10. Import a valid Project 1 `papers.tsv` file through a file chooser with a preview/count confirmation and an all-or-nothing transaction.
11. Close and reopen the application with paper data, reading state, favourites, and notes intact.

### 3.2 Defaults

- No login or account setup; one local library per working directory.
- New papers start as `Unread` and not favourited.
- Library pages contain twenty papers, ordered by descending ID. Re-run the active filters after a successful mutation, and clamp the page if its final row was removed.
- Ordinary text search is case-insensitive literal substring matching. A typed `%` or `_` is a literal character rather than an SQL wildcard. Tags use case-insensitive exact matching.
- Filters are combined using AND. An empty filter imposes no constraint. Show both the matching count and the library-wide summary counts with clear labels.
- Year bounds are inclusive, from 1900 to the current calendar year. Reject reversed ranges and malformed years.
- Preserve author order. Trim author and tag entries; reject empty list entries. Deduplicate tags case-insensitively while preserving the first entered spelling.
- Required metadata follows Project 1: title, authors, journal, abstract, tags, and publication year.
- Establish explicit validation limits: title and journal up to 500 characters; author/tag labels up to 200; at most 50 authors and 50 tags per paper; abstract up to 20,000; each note up to 10,000. Errors identify the field and keep the user's draft available for correction.

No network library, automatic PDF fetching, PDF text extraction, collaboration, cloud sync, or authentication is added. Do not introduce patterns merely to increase their count.

## 4. Technology and application source organization

Use Java 17 as the documented minimum, with the existing Java 21 environment used for development checks. Use Apache Derby 10.16.1.1 in embedded mode through JDBC, JUnit 4.13.2, and pinned Maven plugins compatible with the target. Confirm actual dependency resolution and execution during implementation; do not claim them verified at design time.

Swing avoids the JavaFX module and packaging setup while supporting the required desktop interactions. Retain a standard Maven layout:

```text
Project2/
  .git/
  .gitignore
  pom.xml
  README.md
  src/main/java/Main.java
  src/test/java/...
  docs/
    superpowers/specs/2026-12-04-paper-knowledge-base-project2-design.md
    AI_USAGE_LOG.md
    ARCHITECTURE.md
    DEMO_SCRIPT.md
```

`Main.java` contains the application types as independent top-level types; only `Main` is public. Physical co-location must not merge their responsibilities. JUnit tests use the same default package and can access the package-visible types. Test code and Maven configuration are not merged into `Main.java`.

Planned commands: `mvn clean test package`, `mvn exec:java`, and `java -jar target/paper-knowledge-base-2.0.0.jar`. Package dependencies with the runnable JAR. No manual database server startup, schema scripts, driver downloads, or source path edits are required; Maven still requires its normal first-build dependency access.

## 5. Responsibilities and patterns

| Type or responsibility | Owns | Depends on |
| --- | --- | --- |
| `Main` | Bootstrap, dependency assembly, GUI startup | Database, DAO, service, controller, view |
| `Paper`, `ReadingStatus`, `ReadingNote`, `PaperFilter`, `LibraryStatistics` | Domain values and defensive collection copies | Java standard library |
| `PaperDao` | Storage contract for reads and writes | Domain values |
| `DerbyPaperDao` | Prepared SQL, result mapping, transactions | Embedded database connection factory |
| `Database` | Embedded database creation, schema version, connection ownership and shutdown | JDBC |
| `PaperService` | Validation, workflow decisions, import policy, business operations | `PaperDao`, clock/year source where needed |
| `LegacyPaperReader` | Read-only parsing and full validation of Project 1 file format | Java I/O and domain values |
| `LibraryController` | Connect view events to service actions and background workers | Service, view |
| `LibraryFrame`, paper and note dialogs | Layout, draft fields, presentation of results/errors | Controller callbacks and domain display values |
| `PaperTableModel` | Column values and table-change notifications | Paper snapshots and `AbstractTableModel` |

MVC separates event coordination and presentation from domain rules. DAO keeps JDBC out of services and event handlers. The table model's existing Swing listener mechanism provides an appropriate observer interaction. `PaperTableModel` extends `AbstractTableModel`; DAO implementations satisfy their interface polymorphically. Entity encapsulation and service/DAO contracts provide the other OOP boundaries.

Avoid a mutable global Singleton connection. Acquire connections for bounded DAO operations, close statements/result sets/connections with try-with-resources, and reuse a single connection only inside one logical transaction. Translate database exceptions into meaningful storage errors with technical causes retained for diagnostics.

## 6. GUI flow and error behaviour

The initial window fits a 1366 by 768 desktop without requiring a resize; remain usable at 1280 by 720 through layout managers, scroll panes, and sensible minimum sizes. Use a neutral light palette, clear typography, and labelled controls rather than decorative animation.

The main view contains:

- Header with the library title and `Add Paper`, `Import Project 1`, and `Refresh` actions.
- Search and filter controls with `Search` and `Clear Filters` actions.
- Summary counts and a paginated paper table with readable status/favourite columns.
- A selected-paper details area with metadata, reading controls, notes, and explicit edit/delete actions.
- Footer showing current page, matching count, and the last operation result.

No selection means editing, deleting, changing status, and adding notes are disabled. Apply actions using the selected paper's ID, never a table row position after filtering or sorting. New/edit forms are prefilled appropriately and retain drafts on validation/storage failure. Cancel and window-close prompt before discarding changed drafts. Destructive confirmation identifies the paper or note.

Use named actions, keyboard navigation, accessible labels, Enter for searching, and Escape to cancel a dialog where safe. For keyboard shortcuts, take the platform menu shortcut mask rather than assuming one operating system.

Run JDBC and file import work outside the Swing event dispatch thread. Only update Swing components on that thread. Disable conflicting actions while a write is pending. A completed background search may update the screen only if it still belongs to the latest filter/page request. Closing the application while work is pending must wait or offer a safe cancellation path without reporting an uncommitted write as saved.

Empty libraries and empty search results have explicit messages. A failed read must show a storage error, not silently display an empty library. A failed save must not show success or discard the draft. Startup failures show an English error with an actionable database path; unexpected errors go to a local diagnostic log.

## 7. Derby schema and transactions

Default persistent location: `data/paperkb-db` under the project working directory. Tests supply isolated temporary paths or uniquely named in-memory databases. Directory creation and schema initialization happen automatically. The schema version is stored so an incompatible version produces a clear error instead of being overwritten.

| Table | Main columns and constraints |
| --- | --- |
| `SCHEMA_INFO` | Schema version record |
| `PAPERS` | Identity `ID` primary key, `TITLE`, `PUBLICATION_YEAR`, `JOURNAL`, `ABSTRACT_TEXT` CLOB, `READING_STATUS`, `FAVOURITE`, creation/update timestamps |
| `PAPER_AUTHORS` | `PAPER_ID` foreign key, `AUTHOR_ORDER`, `AUTHOR_NAME`; composite primary key on paper/order |
| `PAPER_TAGS` | `PAPER_ID` foreign key, normalized tag key, display tag; uniqueness per paper and normalized tag |
| `READING_NOTES` | Identity `ID`, `PAPER_ID` foreign key, `NOTE_TEXT` CLOB, creation/update timestamps |
| `IMPORT_HISTORY` | SHA-256 source-content hash primary key, import timestamp and imported/skipped counts |

Foreign keys prevent orphan rows. Deleting a paper removes its authors, tags, and notes in the same transaction, using a deliberate deletion order or a verified Derby cascade definition. Updates that replace author/tag lists are atomic. An unsuccessful step rolls back the whole aggregate write.

Database reads include filtered paginated search and matching count, paper lookup by ID, note retrieval, and aggregate statistics. Writes include paper insertion, metadata update, paper deletion, status changes, favourite changes, note insertion/update/deletion, and import. These are real reachable workflows, not unused methods added to claim rubric coverage.

Prepared statements bind all input. Search helpers escape SQL LIKE metacharacters with a consistent escape character. Use relational author/tag predicates without multiplying paper rows, and paginate distinct papers with a stable ID order. Read CLOB data while its owning connection is valid. Database identity allocation replaces Project 1's file-based next-ID allocation.

## 8. Import and preservation of Project 1 data

Read the original `PAPERKB` version-1 TSV/Base64 format using its actual header and seven-column encoding. Do not change, rewrite, rename, or delete the selected source file.

Validate the complete file before any database mutation: header/version, positive and unique legacy IDs, next-ID consistency, Base64 fields, metadata constraints, lists, and year bounds. Corrupted or invalid files produce an error without partially imported data.

Import is explicit and user initiated. The GUI previews the record count and reports imported/skipped counts after commit. Derby assigns fresh IDs; the message explains that IDs may differ from the file's original IDs. Imported records start `Unread`, not favourited, with no notes.

Use the source file's SHA-256 content hash to prevent replaying a completed import. Within a new file, skip an existing paper when normalized title, ordered authors, year, and journal match. Keep that existing record's metadata and reading information unchanged. Report skipped records; do not silently merge or overwrite them. Write imported rows and import-history record in a single transaction. Roll back both if any database operation fails.

## 9. Verification acceptance conditions

Use JUnit 4 and real Derby databases for DAO tests, rather than mocking JDBC. Use a small in-memory DAO fake for focused service validation where it improves isolation. At least fifteen well-named cases must collectively cover:

1. Automatic schema creation in an empty database directory.
2. Insert and read a paper with ordered authors, multiple tags, Unicode, and multiline abstract.
3. Atomic metadata update and child author/tag replacement.
4. Paper deletion and related-note cleanup.
5. Persistence after closing connections and reopening a disk database.
6. Case-insensitive keyword and author search, exact tag matching, and inclusive year boundaries.
7. Literal wildcard characters and quoted input without SQL injection or accidental pattern matching.
8. Combined filters and stable page boundaries with more than twenty records.
9. Reading-status and favourite persistence, including accurate statistics.
10. Note add/edit/delete and refusal to attach notes to missing papers.
11. Required-field, length-limit, malformed list, and future-year rejection without writes.
12. Returned collection mutation does not change stored entity values.
13. Valid Project 1 import and complete metadata preservation.
14. Repeat-import idempotence and existing-paper duplicate skipping.
15. Invalid import rejection and transaction rollback after a forced storage failure.

Run `mvn clean test package`, inspect the actual Surefire case counts and failures, and launch the executable JAR. Perform actual GUI checks for empty state, add, validation feedback, selection, filtered update/delete, reading changes, notes, import, restart persistence, and safe cancellation. Verify the actual UI rendering and controls rather than claiming GUI verification from unit tests alone.

The list is coverage intent, not a requirement to force every scenario into exactly fifteen test methods. Add focused cases when boundaries or regressions require them. Record only checks that actually ran.

## 10. Development evidence and delivery

Commit functional increments as they are completed using genuine dates and the configured identity. Commit the Project 1 baseline before product changes when implementation starts. Do not fabricate earlier work, another member's commits, or a failure that did not occur. Retain real failing-test output and the fix/test commit when a defect is discovered.

The AI usage log begins with the user's actual extension request and approved scope. Update it for GUI, DAO, business logic, tests, debugging, and documentation. UI revision records must distinguish a design review before implementation from a correction to working code; do not present invented screenshots or discarded ideas as observed defects. Document two real UI review/revision cases as they occur.

Prepare the report using the provided Assignment 2 template. Fill technical records from actual classes, screenshots, tests, and commits; remove template examples from populated sections. Student explanations in 1.2 and 2.2, actual contribution percentages, and each member's spoken recording remain human inputs. Do not reuse the old 50/50 percentages as evidence of Project 2 work.

No GitHub remote is configured in the inspected Project 1 repository. Build and preserve the local history now; obtain an existing repository URL or explicit repository-publication instruction before remote creation/push. The final pair-work compliance check must flag a missing URL rather than claim it present.

Deliver a dedicated Project 2 ZIP under `outputs/project2/`, named `P24_26366330_26375893.zip`, containing the source project including its complete independent `.git`, the report, and the final Project 2 demonstration when available. Use an archive method that includes hidden `.git` files. Exclude build output, live Derby database/lock files, private diagnostic data, and unrelated Project 1/peer-assignment material. Keep the Project 1 ZIP intact.

## 11. Review and next stage

This specification records the approved conversational design as a concrete reviewable artifact. After the user approves this document, write the implementation plan with ordered changes, tests, actual Git checkpoints, documentation, and delivery checks. The user then reviews that plan and selects its execution method before implementation begins.
