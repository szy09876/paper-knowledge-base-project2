# Paper Knowledge Base Project 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `executing-plans` for inline execution or `subagent-driven-development` if the user chooses delegation. Implement task by task and track the checkbox steps. Do not spawn agents without the user's choice or another applicable explicit instruction.

**Goal:** Extend the submitted Project 1 paper library into a usable English Swing desktop application with Derby persistence, reading workflows, JUnit 4 coverage, real Git history, and evidence-based submission materials.

**Architecture:** Keep all application types in `src/main/java/Main.java` as the user requested. Separate immutable domain values, a transactional JDBC DAO, business services, an MVC controller, and Swing views within that source file. Tests and documentation remain separate files.

**Tech Stack:** Java 17 minimum, Swing, Apache Derby 10.16.1.1 Embedded, JDBC, JUnit 4.13.2, Maven. Development checks use the installed Java 21 runtime.

**Spec:** [Approved design](../specs/2026-12-04-paper-knowledge-base-project2-design.md).

**Review state:** The user approved the written specification. This plan awaits user review and execution-method selection before product implementation.

## Global Constraints

- Work in `C:/Users/74319/Documents/Codex/2026-10-21/ba/Project2`, its own repository with its own `.git` directory. Do not modify the Project 1 ZIP or dirty Desktop worktree.
- Application source: `src/main/java/Main.java`; only `Main` is public. Tests use the default package in `src/test/java/`.
- Use Java 17 as the documented minimum, with the existing Java 21 environment used for development checks.
- Use Apache Derby 10.16.1.1 in embedded mode through JDBC, JUnit 4.13.2, and pinned Maven plugins compatible with the target.
- All UI messages, code comments, README, technical report text, and AI records are English.
- No login or account setup; one local library per working directory.
- Default persistent location: `data/paperkb-db` under the project working directory. Tests must isolate their databases.
- New papers start as `Unread` and not favourited.
- Library pages contain twenty papers, ordered by descending ID. Clamp the page after mutations remove its last row.
- Filters combine using AND; blank means unconstrained. Text searches are case-insensitive literal substrings; tags are case-insensitive exact matches.
- Year bounds are inclusive, from 1900 to the current calendar year. Reject reversed ranges and malformed years.
- Preserve author order. Trim author/tag entries, reject empty entries, and deduplicate tags case-insensitively while retaining the first spelling.
- Required fields: title, authors, year, journal, abstract, tags. Title/journal: 500 characters; author/tag labels: 200; at most 50 authors/tags; abstract: 20,000; note: 10,000.
- SQL, file reads, and imports run outside Swing's event dispatch thread. Swing updates run on that thread. Never save against a table row index in place of a paper ID.
- Read failures are errors, not empty success results. Failed writes retain drafts and do not report success.
- Import reads original version-1 TSV/Base64 without altering its source; complete-file validation precedes a single transaction. Imported records receive database IDs, `Unread`, no favourite, and no notes.
- Record actual Git dates, authors, checks, and defects. Do not invent teammate commits, prior development, before/after screenshots, test failures, or completed human reviews.
- Sections 1.2 and 2.2 of the Assignment 2 template remain student-authored; prepare evidence, not their answers or signatures.
- Plan a video within five minutes with both members speaking and four template items covered. A finished silent GUI recording may be supporting footage but is not a final compliant spoken demonstration.
- Pair work needs an actual GitHub repository URL. No remote was found; do not create/publish/push remotely without the needed repository identity and authority.
- Final ZIP: `../outputs/project2/P24_26366330_26375893.zip`; include source project and complete `.git`, report, and completed demonstration when available. Do not label the package submission-ready while required human material is missing.

## Review Focus

1. A slow search completes after a newer search or a paper selection: discard stale results; never overwrite another paper's detail panel. Pin in Task 8.
2. Deleting the final row on a filtered last page: preserve filters, move to the final valid page, clear invalid selection, and show matching versus global counts. Pin in Tasks 4 and 8.
3. Cancelling or closing a dirty form, including after a storage failure: keep a draft until the user explicitly discards it; no unconfirmed writes. Pin in Task 9.
4. Project 1 import fails after some inserts or is repeated: roll back the entire import and its history record; repeated content changes nothing. Pin in Task 7.
5. A second application instance, a locked database, or a database with an unsupported schema version: show a useful startup error without overwriting data. Pin in Tasks 2 and 10.

---

## File and type map

| Path | Responsibility |
| --- | --- |
| `src/main/java/Main.java` | All application types, separated by responsibility and section comments |
| `src/test/java/PaperModelTest.java` | Defensive copies and domain snapshots |
| `src/test/java/DatabaseTest.java` | Schema, version, disk reopening, lock errors |
| `src/test/java/DerbyPaperDaoTest.java` | CRUD aggregates, search, pages, reading state, notes, rollback |
| `src/test/java/PaperServiceTest.java` | Business validation, normalization, workflow rules |
| `src/test/java/LegacyImportTest.java` | Actual Project 1 format, repeat detection, duplicate policy, rollback |
| `src/test/java/LibraryControllerTest.java` | Request ordering, selection identity, mutation refresh/page clamping |
| `src/test/java/GuiSmokeTest.java` | Explicitly headful Swing interaction tests |
| `src/test/java/TestData.java` | Test-only paper fixtures and valid legacy-file encoding |
| `pom.xml`, `.gitignore`, `README.md` | Build, generated-file exclusions, accurate startup instructions |
| `docs/PROJECT1_BASELINE.md` | Original snapshot path, SHA-256, and observed differences |
| `docs/AI_USAGE_LOG.md`, `docs/UI_REVISIONS.md`, `docs/VERIFICATION.md` | Factual development and check records |
| `docs/ARCHITECTURE.md`, `docs/DEMO_SCRIPT.md` | Actual architecture/schema and spoken-demo plan |
| `tools/package_submission.py` | Archive allowlist including `.git`; no live data or cached build output |
| `../outputs/project2/Assignment2_Report.docx` | Template-based technical report draft/final according to completion state |

All task file paths below are relative to `Project2` unless explicitly absolute. Use `apply_patch` for source/document edits. A copy operation is appropriate when preserving an existing baseline verbatim.

## Task 1: Record and run the real Project 1 baseline

**Files:** Create `src/main/java/Main.java`, `pom.xml`, `.gitignore`, `README.md`, `docs/PROJECT1_BASELINE.md`, `docs/AI_USAGE_LOG.md`.

**Interfaces:** Consumes the original submitted default-package `Main.java` and Maven `Main` entry point. Produces a reproducible baseline commit before GUI/database replacement.

- [ ] Copy the original `../outputs/P24_26366330_26375893/PaperKnowledgeBase/src/main/java/Main.java` and `pom.xml` unchanged into the corresponding Project 2 paths. Calculate SHA-256 using `Get-FileHash -Algorithm SHA256`; record it with the source path and actual date in `docs/PROJECT1_BASELINE.md`.
- [ ] Ignore `/target/`, `/data/`, `/derby.log`, `/logs/`, `/work/`, and IDE files. Do not ignore `.git` in packaging code or commit live database files.
- [ ] Run `mvn -q clean package`; then pipe `0` into `mvn -q exec:java`. Confirm the CUI menu and normal exit. Record output and exit codes as baseline observations.
- [ ] Start the AI log with the actual request to extend Project 1, the approved spec, and the code's AI-assisted provenance. Do not claim this new baseline commit was made in October.
- [ ] Commit only the baseline, its config, and factual records: `git commit -m "chore: preserve submitted Project 1 baseline"`.

## Task 2: Establish immutable models and Derby initialization

**Files:** Modify `Main.java`, `pom.xml`, `README.md`; create `PaperModelTest.java`, `DatabaseTest.java`, `TestData.java`.

**Interfaces produced:**

```java
enum ReadingStatus { UNREAD, READING, READ }
record PaperDraft(String title, List<String> authors, int year,
                  String journal, String abstractText, List<String> tags) {}
record Paper(int id, PaperDraft metadata, ReadingStatus status,
             boolean favourite, Instant createdAt, Instant updatedAt) {}
record ReadingNote(int id, int paperId, String text,
                   Instant createdAt, Instant updatedAt) {}
record PaperFilter(String keyword, String author, Integer fromYear,
                   Integer toYear, String tag, ReadingStatus status,
                   boolean favouritesOnly) {
    static PaperFilter all();
}
record PaperPage(List<Paper> papers, int matchingCount, int page,
                 int pageSize) {}
record LibraryStatistics(int total, int unread, int reading, int read,
                         int favourites) {}
final class Database implements AutoCloseable {
    Database(Path directory) throws SQLException, IOException;
    Connection connect() throws SQLException;
    void initialize() throws SQLException;
    public void close() throws SQLException;
}
```

Use compact constructors to copy lists in `PaperDraft` and `PaperPage`. Domain records carry state; do not put SQL or Swing references inside them. `PaperFilter.all()` yields empty text constraints, null bounds/status, and `false` favourites-only.

- [ ] Update `pom.xml` to Java release 17 and version `2.0.0`. Add Derby `10.16.1.1`, its required `derbyshared` runtime if not transitively resolved, and JUnit `4.13.2` with test scope. Pin compiler `3.13.0`, Surefire `3.5.2`, exec `3.5.0`, and shade `3.6.0`. Keep `Main` as the default-package entry point. Verify dependency compatibility by actually compiling and loading Derby.
- [ ] Write a failing defensive-copy test and fresh-database test. Test fixture signature: `TestData.draft(String title, int year)` returns valid authors `["Alice Chen"]`, journal `"Research Journal"`, abstract `"A test abstract."`, tags `["Research"]`.

```java
@Test public void protectsAuthorListFromExternalMutation() {
    List<String> authors = new ArrayList<>(List.of("Alice"));
    PaperDraft draft = new PaperDraft("Title", authors, 2024,
        "Journal", "Abstract", List.of("Tag"));
    authors.clear();
    assertEquals(List.of("Alice"), draft.authors());
    assertThrows(UnsupportedOperationException.class,
        () -> draft.authors().clear());
}
```

- [ ] Run `mvn -Dtest=PaperModelTest,DatabaseTest test`; verify actual compile/test failure before new types exist.
- [ ] Replace baseline application internals with the domain types and `Database`. Keep an executable `Main` that initializes and shuts down a database until Task 8 installs the GUI. Do not retain an obsolete success path that only runs the old file repository.
- [ ] Implement `initialize()` in a transaction: check metadata for `SCHEMA_INFO`, create all six approved tables and version `1` on a fresh database, and reject unsupported versions. Table constraints enforce status values, non-null columns, author position uniqueness, tag uniqueness, and note parent references. If schema tables exist without valid version metadata, stop clearly rather than recreating or dropping tables.
- [ ] Add tests `createsSchemaInEmptyDirectory`, `reopeningDoesNotRecreateSchema`, `rejectsUnsupportedSchemaWithoutChangingIt`, and `closesOnlyItsOwnDatabase`. Use JUnit `TemporaryFolder` for directories; verify Derby's expected successful shutdown SQLState (`08006`) is treated as normal, without swallowing unrelated errors.
- [ ] Run model/database tests; record actual results. Commit `feat: initialize embedded Derby and immutable paper models`.

## Task 3: Persist and read complete paper aggregates atomically

**Files:** Modify `Main.java`; create `DerbyPaperDaoTest.java` and test fixture helpers.

**Interfaces produced:**

```java
interface PaperDao {
    Paper insert(PaperDraft draft) throws SQLException;
    Optional<Paper> findById(int id) throws SQLException;
    Paper updateMetadata(int id, PaperDraft draft) throws SQLException;
    boolean delete(int id) throws SQLException;
}
final class DerbyPaperDao implements PaperDao {
    DerbyPaperDao(Database database);
}
```

Start with this four-operation contract and implement it completely. Tasks 4, 6, and 7 extend the interface and implementation together. Do not introduce methods with unsupported-operation bodies or undeclared return types to keep an intermediate task compiling.

- [ ] Write `insertsAndReadsOrderedAuthorsUnicodeTagsAndMultilineAbstract` using a real temporary Derby database.

```java
@Test public void insertsAndReadsCompletePaper() throws Exception {
    PaperDraft draft = new PaperDraft("研究 O'Brien", List.of("Zoe", "Alice"),
        2024, "Journal", "First line\nSecond line", List.of("AI", "教育"));
    Paper stored = dao.insert(draft);
    Paper loaded = dao.findById(stored.id()).orElseThrow();
    assertEquals(draft, loaded.metadata());
    assertEquals(ReadingStatus.UNREAD, loaded.status());
    assertFalse(loaded.favourite());
}
```

- [ ] Run the specific DAO test before implementing insert/mapping; retain its actual failure.
- [ ] Implement generated-ID insertion and ordered author/tag child insertion on the same connection/transaction. Materialize CLOB contents inside the connection scope. Store timestamps consistently as UTC instants converted to/from JDBC timestamps.
- [ ] Implement metadata replacement without resetting reading status, favourite state, creation time, or existing notes. Missing IDs produce a typed not-found error; never upsert silently.
- [ ] Implement deletion with child/notes cleanup in one transaction. Add tests `replacesAuthorsAndTagsWithoutResettingReadingData`, `deletesAggregateWithoutOrphans`, `returnsEmptyForMissingPaper`, and `keepsDataAcrossDatabaseReopen`.
- [ ] Add `rollsBackParentAndChildrenWhenAnAuthorWriteFails`: bypass service validation with a DAO draft containing an over-limit author, assert a storage exception, and verify no paper/child rows remain. Do not weaken database column constraints to make it pass.
- [ ] Run DAO/database/model tests. Commit `feat: add transactional paper DAO operations`.

## Task 4: Add SQL filtering, stable pagination, and statistics

**Files:** Modify `Main.java` and `DerbyPaperDaoTest.java`.

**Interfaces:** Consume `PaperFilter` and DAO CRUD. Extend `PaperDao` and implement these methods together. Return effective page in `PaperPage` after clamping.

```java
PaperPage search(PaperFilter filter, int page, int pageSize) throws SQLException;
LibraryStatistics statistics() throws SQLException;
```

- [ ] Write tests for combined AND filters, author order-independent searching, exact tags, inclusive years, blank filters, `%`, `_`, escape characters, apostrophes, and SQL-looking strings.

```java
@Test public void treatsWildcardCharactersAsLiteralText() throws Exception {
    Paper literal = dao.insert(TestData.draft("100%_coverage", 2024));
    dao.insert(TestData.draft("100Xcoverage", 2024));
    PaperFilter filter = new PaperFilter("%_", "", null, null, "", null, false);
    PaperPage page = dao.search(filter, 1, 20);
    assertEquals(1, page.matchingCount());
    assertEquals(literal.id(), page.papers().get(0).id());
}
```

- [ ] Run the targeted query tests; record the observed failures.
- [ ] Build a single shared WHERE predicate/bindings helper for count and row queries. Bind all values with `PreparedStatement`; escape LIKE literals using `!` consistently (`!` becomes `!!`, `%` becomes `!%`, `_` becomes `!_`, with `ESCAPE '!'`). Use `EXISTS` for child author/tag filters, not a join that duplicates paper rows. Query CLOB keywords through a Derby-supported operation; verify that actual SQL with tests.
- [ ] Query count and page on one consistent read transaction so returned count and rows agree. Order `ID DESC`; clamp requested page to `max(1, ceil(count/pageSize))`; reject non-positive pages and page sizes outside 1-100. Use twenty rows for the GUI.
- [ ] Seed 23 papers; verify page sizes 20/3, no repeated IDs, and descending order. Delete all rows from page 2 and assert requesting page 2 returns page 1 while preserving filters. Check empty results return effective page 1 and zero count.
- [ ] Implement one aggregate statistics query for total/unread/reading/read/favourites. Verify status totals add up and remain independent of current search filters.
- [ ] Run DAO tests and commit `feat: search and paginate Derby library with accurate statistics`.

## Task 5: Enforce business rules and preserve drafts on invalid input

**Files:** Modify `Main.java`; create `PaperServiceTest.java`.

**Interfaces produced:**

```java
final class ValidationException extends IllegalArgumentException {
    ValidationException(String message);
}
final class StorageException extends RuntimeException {
    StorageException(String message, Throwable cause);
}
final class NotFoundException extends RuntimeException {
    NotFoundException(String message);
}
final class PaperService {
    PaperService(PaperDao dao, Clock clock);
    PaperDraft validate(PaperDraft draft);
    PaperFilter validate(PaperFilter filter);
    Paper add(PaperDraft draft);
    Paper edit(int id, PaperDraft draft);
    boolean delete(int id);
    Optional<Paper> find(int id);
    PaperPage search(PaperFilter filter, int page, int pageSize);
    LibraryStatistics statistics();
}
```

- [ ] Write tests against a JUnit temporary Derby fixture, or a small fully implemented test-only DAO fake if finer validation isolation is needed. Inject `Clock.fixed(Instant.parse("2026-12-04T00:00:00Z"), ZoneOffset.UTC)` so year tests stay deterministic.

```java
@Test public void rejectsFutureYearWithoutWriting() {
    PaperDraft invalid = TestData.draft("Future paper", 2027);
    ValidationException error = assertThrows(ValidationException.class,
        () -> service.add(invalid));
    assertTrue(error.getMessage().contains("Year"));
    assertEquals(0, service.statistics().total());
}
```

- [ ] Run validation tests before implementing service validation.
- [ ] Implement required-field/length/list/year/range rules from the global constraints. Normalize on copies; return a new validated draft; never mutate a caller-owned list or an existing paper on validation failure. Reject null drafts/status and invalid IDs explicitly.
- [ ] Deduplicate tags by `Locale.ROOT` normalized spelling, retaining first display spelling. Preserve author order. Convert JDBC errors to `StorageException` with cause; never return empty success on errors. Missing edit/note targets yield `NotFoundException`.
- [ ] Test maximum-length acceptance and one-character overflow; whitespace-only fields; trailing commas/empty authors; 50 versus 51 authors/tags; 1900 and current year; reversed range; preservation of stored metadata after an invalid update.
- [ ] Implement every query/writer wrapper declared in this task. Add reading/import contracts only when their owning tasks implement them. Run relevant tests and commit `feat: validate paper workflows in a separate service layer`.

## Task 6: Persist reading progress, favourites, and notes

**Files:** Modify `Main.java`, `DerbyPaperDaoTest.java`, `PaperServiceTest.java`.

**Interfaces:** Extend `PaperDao` and `PaperService` together. Note mutations include both paper ID and note ID, preventing edits/deletions on another selected paper.

```java
// PaperDao additions
Paper setStatus(int id, ReadingStatus status) throws SQLException;
Paper setFavourite(int id, boolean favourite) throws SQLException;
List<ReadingNote> notes(int paperId) throws SQLException;
ReadingNote addNote(int paperId, String text) throws SQLException;
ReadingNote updateNote(int paperId, int noteId, String text) throws SQLException;
boolean deleteNote(int paperId, int noteId) throws SQLException;
// PaperService additions
Paper setStatus(int id, ReadingStatus status);
Paper setFavourite(int id, boolean favourite);
List<ReadingNote> notes(int paperId);
ReadingNote addNote(int paperId, String text);
ReadingNote editNote(int paperId, int noteId, String text);
boolean deleteNote(int paperId, int noteId);
```

- [ ] Add failing tests for status transitions, favourites, note lifecycle, missing parents, whitespace-only notes, over-limit notes, and cross-paper note IDs.

```java
@Test public void cannotEditANoteThroughAnotherPaper() throws Exception {
    Paper first = dao.insert(TestData.draft("First", 2024));
    Paper second = dao.insert(TestData.draft("Second", 2024));
    ReadingNote note = dao.addNote(first.id(), "Keep this insight.");
    assertThrows(NotFoundException.class,
        () -> service.editNote(second.id(), note.id(), "Wrong paper"));
    assertEquals("Keep this insight.", dao.notes(first.id()).get(0).text());
}
```

- [ ] Run the new targeted tests and verify their genuine failures.
- [ ] Implement status/favourite as targeted updates preserving metadata/notes and updating modification time. Implement note queries ordered by creation time and ID; mutations require matching parent ID. Update timestamps only on successful changes.
- [ ] Add disk-reopen checks for status, favourites, and edited notes. Re-check statistics after changes and deletions. Verify deleting a paper removes its notes atomically.
- [ ] Run database/business tests and commit `feat: track reading progress favourites and research notes`.

## Task 7: Import original Project 1 files safely

**Files:** Modify `Main.java`; create `LegacyImportTest.java`; extend `TestData.java` with a version-1 writer used only for test fixtures.

**Interfaces produced:**

```java
record LegacyImportPreview(Path source, String sha256, List<PaperDraft> papers) {}
record ImportResult(int imported, int skipped, boolean alreadyImported) {}
final class LegacyPaperReader {
    LegacyImportPreview read(Path file) throws IOException;
}
// PaperDao addition
ImportResult importBatch(LegacyImportPreview preview) throws SQLException;
// PaperService additions
LegacyImportPreview previewImport(Path file);
ImportResult importPapers(LegacyImportPreview preview);
```

Copy lists in the preview record. `PaperService.previewImport` invokes the reader and validates every draft. `importPapers` revalidates the preview and invokes one `dao.importBatch` transaction; the importer does not reread a different file between confirmation and execution. The SHA-256 corresponds to the exact bytes parsed for that preview.

- [ ] Add a real-format fixture writer: first line `PAPERKB\t1\t<nextId>`; each line has legacy ID, Base64 title, comma-joined independently Base64 authors, year, Base64 journal, Base64 abstract, comma-joined Base64 tags. Use UTF-8 throughout.
- [ ] Test complete roundtrip with multiline abstract and Unicode, invalid Base64, malformed header, unsupported version, invalid metadata, duplicate IDs, next-ID inconsistency, and empty valid library.
- [ ] Run tests before adding reader implementation; confirm the new-code failure rather than accepting an unrelated environment failure.
- [ ] Implement parse-all-before-write and source hash calculation from the bytes read. `read()` never creates or overwrites the source path. Service validation produces one preview with the complete valid draft list.
- [ ] In the DAO, start one transaction; check SHA-256 history; skip duplicates based on normalized title + ordered authors + year + journal against existing rows and rows already inserted in this batch. New rows receive fresh IDs/default reading state. Save history and imported/skipped counts only when all writes succeed.
- [ ] Test replay returns `alreadyImported=true` without mutation; same logical paper in different file skips without overwriting its notes/status; imported IDs are newly allocated; source SHA-256 unchanged after import.
- [ ] Add rollback test that forces a late insert failure, such as an over-limit second draft passed directly to the DAO. Assert first paper and history record are both absent; importing a corrected preview can then succeed. Failure injection must use real transaction/constraint behaviour, not a fake method that always throws before insertion.
- [ ] Run import/DAO/service tests and commit `feat: import Project 1 libraries with atomic replay protection`.

## Task 8: Build the library GUI and controller request discipline

**Files:** Modify `Main.java`; create `LibraryControllerTest.java`; begin `docs/UI_REVISIONS.md` and `docs/VERIFICATION.md`.

**Interfaces produced:**

```java
record LibrarySnapshot(PaperPage page, LibraryStatistics statistics) {}
record PaperDetail(Paper paper, List<ReadingNote> notes) {}
interface LibraryView {
    void showLibrary(LibrarySnapshot snapshot);
    void showDetail(PaperDetail detail);
    void clearDetail();
    void showError(String message);
    void showBusy(boolean busy);
    void showMessage(String message);
}
final class LibraryController {
    LibraryController(PaperService service, LibraryView view,
                      Executor background, Executor ui);
    void search(PaperFilter filter, int page);
    void select(Integer paperId);
    void refresh();
    boolean hasPendingWrite();
}
final class LibraryFrame extends JFrame implements LibraryView {}
final class PaperTableModel extends AbstractTableModel {
    void setPapers(List<Paper> papers);
    Paper paperAt(int modelRow);
}
```

Pass a single background executor to serialize database writes and avoid competing import transactions in this one-user application. UI executor is `SwingUtilities::invokeLater`. Tests inject controlled executors to complete old requests after new requests. Keep separate search/selection generation counters, and invalidate selection loads when a new library result is applied.

- [ ] Write failing controller tests `ignoresSearchThatCompletesAfterNewerSearch`, `ignoresDetailForPreviousSelection`, `clearsDetailWhenSelectionDisappears`, and `showsReadFailureInsteadOfEmptyLibrary`. Use a recording `LibraryView` and queued test executors; do not require a real monitor for these tests.
- [ ] Run `mvn -Dtest=LibraryControllerTest test` before controller implementation.
- [ ] Implement library snapshot loads, search generation checks, selection ID checks, busy/error results, and page clamp propagation. UI callbacks must be scheduled through the UI executor.
- [ ] Build the light, resizable main frame with labelled search/year/author/tag/status/favourite controls, action buttons, summary counts, a table, pagination, and scrollable details/notes area. Start at a size fitting 1366 by 768 and verify controls at 1280 by 720.
- [ ] Wire table selection using `convertRowIndexToModel` and `paperAt(modelRow).id()`. Disable selection actions when no row is selected; never use the displayed row number as persistent identity. Initial empty state and empty search have different messages.
- [ ] Replace bootstrap-only `Main` with off-EDT database initialization and EDT frame creation. Display a startup dialog on failure; preserve exception details in a local log. Closing pending writes offers to wait and cannot kill a transaction while showing it as saved.
- [ ] Run controller tests and a visible GUI launch. Record actual screenshots and any issues in `UI_REVISIONS.md`; do not invent two historical UI mistakes if none have yet occurred.
- [ ] Commit `feat: add responsive Swing library browser and MVC controller`.

## Task 9: Complete edit, note, reading, delete, and import interactions

**Files:** Modify `Main.java`, `LibraryControllerTest.java`; create `GuiSmokeTest.java`; update UI revision and verification records.

**Interfaces produced:**

```java
final class PaperEditorDialog extends JDialog {
    PaperEditorDialog(Window owner, PaperDraft initial,
                      Consumer<PaperDraft> save);
    void saveFailed(String message);
    void saveCompleted();
}
final class NoteEditorDialog extends JDialog {
    NoteEditorDialog(Window owner, String initial, Consumer<String> save);
    void saveFailed(String message);
    void saveCompleted();
}
```

Add controller methods matching service operations: `add(PaperDraft)`, `edit(int,PaperDraft)`, `delete(int)`, `setStatus(int,ReadingStatus)`, `setFavourite(int,boolean)`, `addNote(int,String)`, `editNote(int,int,String)`, `deleteNote(int,int)`, `previewImport(Path)`, `importPapers(LegacyImportPreview)`. Pass success/failure callbacks for editor operations so dialogs close only after success. Capture IDs and drafts before starting background work.

- [ ] Add controller tests for filtered-page refresh after delete and for preserving the active filter after a status/favourite change. Test that a failing write invokes error callbacks without success messages or closing the editor.
- [ ] Implement editors with labelled fields, required indicators, wrapped abstract/note text, English field-specific errors, Save/Cancel, dirty tracking, and confirmation on changed draft close. Prefill edit fields with current values. Escape routes through the same dirty-draft confirmation.
- [ ] Add explicit headful tests for typing an invalid year then correcting it without losing fields; cancelling a new form without inserting; refusing discard then keeping draft text; and retaining draft text after a forced service/storage failure. Tests must opt into a `gui-tests` Maven profile so ordinary headless `mvn test` remains deterministic. An opt-in test skipped in a headless environment is not GUI-pass evidence.
- [ ] Implement confirmed delete showing paper title/ID, reading controls, favourite toggle, note list and editor. For each mutation disable conflicting actions until completion, then requery the current filter/page and selected detail by ID.
- [ ] Implement import chooser, asynchronous preview, count/ID-reallocation explanation, explicit confirmation, then asynchronous atomic import. Cancel preview without a DAO write. Display imported/skipped/already-imported result and refresh.
- [ ] Manually exercise search, sorted selection, editing, deletion, reading changes, notes, import, and restart. In headful tests use EDT-safe calls and real events/visible windows where feasible; capture the real app state rather than rendering a substitute HTML interface.
- [ ] For any UI problems actually discovered, save before/after captures and record the change, cause, and related commit. If the user has not supplied their own expectation, describe it as an AI implementation review, not a human-directed revision.
- [ ] Run controller/business tests and the explicit GUI profile when desktop access works. Commit `feat: complete library editing reading notes and import flows`.

## Task 10: Verify launch, shutdown, packaging, and end-to-end behaviour

**Files:** Modify `pom.xml`, `Main.java`, `README.md`, test files as needed, and `docs/VERIFICATION.md`.

**Interfaces:** Runnable `Main` manifest, shaded `target/paper-knowledge-base-2.0.0.jar`; no new user configuration.

- [ ] Configure shade to merge JDBC service descriptors with `ServicesResourceTransformer`, remove signature metadata invalidated by shading, and set `ManifestResourceTransformer` `mainClass` to `Main`. Ensure Derby can discover its driver inside the shaded JAR; checking only Maven exec is insufficient.
- [ ] Run `mvn clean test package` and inspect Surefire XML totals. Require at least fifteen meaningful passing tests spanning real Derby operations and business logic; investigate failures without reducing assertions or skipping cases to obtain green.
- [ ] Launch the JAR from an empty temporary working directory with an absolute JAR path. Add/edit papers and notes; close cleanly; launch again and verify persisted metadata/state/notes. Keep this test database out of source and final packaging.
- [ ] Open a second JVM against the same disk database; verify a clear English startup failure and no data overwrite. Add an integration check for unsupported schema. If user cancellation occurs during a pending write, wait for completion before shutdown and verify committed state on restart.
- [ ] At 1280 by 720 and 1366 by 768, capture list/editor/detail states and verify buttons, labels, scrollbars, dialogs, and validation messages fit. Test narrow-window resizing and keyboard navigation; record any actual limitation.
- [ ] Run `mvn exec:java`, `java -jar ...`, and `mvn -Pgui-tests test` only where a desktop is available; state which checks actually ran. Record environment, command, outcome, timestamp, and test totals in verification documentation.
- [ ] Keep real failure/fix evidence for the report's AI defect example. If no suitable observed defect exists, leave the requirement incomplete rather than inserting a deliberate bug to manufacture a case.
- [ ] Commit fixes by root cause when discovered, then `build: package and verify standalone Derby desktop application` for final packaging changes.

## Task 11: Prepare technical documentation and truthful report evidence

**Files:** Create/update `README.md`, `docs/ARCHITECTURE.md`, `docs/AI_USAGE_LOG.md`, `docs/UI_REVISIONS.md`, `docs/DEMO_SCRIPT.md`, `docs/VERIFICATION.md`; create `../outputs/project2/Assignment2_Report.docx` from the supplied template.

**Interfaces:** Documents cite actual classes, test names, screenshots, Git hashes, and results from Tasks 1-10. No report assertion substitutes for a missing check.

- [ ] Write English README with JDK/Maven floors; exact build/run commands; automatic Derby location; source layout; import format/defaults/duplicate policy; search semantics; backup/shutdown instructions; and realistic first-build network needs.
- [ ] Draw the actual type/data relationships and schema in `ARCHITECTURE.md`. Identify MVC, DAO, and Swing listener roles using specific types rather than decorative pattern names. Document the single-file physical layout as a user constraint, not proof of poor separation.
- [ ] Update AI usage by development stage with actual prompts, AI outputs, review corrections, and who performed verification. Link actual UI revisions and actual defect/fix/test commits. Do not claim all AI output was human-designed or independently tested by the students.
- [ ] Use the documents skill and bundled dependencies to edit the actual Assignment 2 template. Populate cover IDs/group, technical UI revision records, pattern table, actual `git log`, tests, tools, and prompt log. Preserve student-authored sections 1.2 and 2.2 for user input and leave genuine missing contribution/remote information explicitly pending outside any final-ready claim.
- [ ] Script a spoken demonstration under five minutes: 0:00-0:35 topic/AI use; 0:35-2:30 GUI add/search/edit/reading/notes; 2:30-3:15 persistence/import; 3:15-4:00 architecture/database; 4:00-4:50 actual AI defect commit/test. Allocate speech to both members. Do not reuse the silent Project 1 video as Project 2 evidence.
- [ ] Render and inspect the edited report using the documents workflow. If the required renderer is unavailable, attempt supported diagnostics and state that limitation; never claim visual QA passed from text extraction alone.
- [ ] Obtain the GitHub URL and actual contribution information if missing. Remote publishing requires actual target/authority. Report students' reflection and spoken-recording needs before final submission packaging; continue independent local work while waiting where possible.
- [ ] Commit technical records `docs: document Project 2 architecture tests and AI collaboration`.

## Task 12: Assemble and inspect the submission archive

**Files:** Create `tools/package_submission.py`; output `../outputs/project2/P24_26366330_26375893.zip`; update `docs/VERIFICATION.md` with the archive manifest result.

**Interfaces:** Packager reads the project root and final report/video paths explicitly. It includes the full ordinary `.git` directory and relevant source/docs, excludes live data/build/log/private files, and never follows symlinks outside the project.

- [ ] Implement a deterministic path allowlist for `src/`, `docs/`, `tools/`, `pom.xml`, `README.md`, `.gitignore`, and `.git/`; exclude transient Git locks and unrelated external paths. Use Python `zipfile` so hidden `.git` contents are included. Report/archive outputs remain outside the Git source project to avoid recursive archives.

```python
with ZipFile(archive_path) as archive:
    names = set(archive.namelist())
    assert "ProjectSource/pom.xml" in names
    assert "ProjectSource/src/main/java/Main.java" in names
    assert "ProjectSource/.git/HEAD" in names
    assert "ProjectSource/.git/config" in names
    assert "Report/Assignment2_Report.docx" in names
    assert archive.testzip() is None
    assert not any("/target/" in n or "/data/" in n for n in names)
```

- [ ] When the final spoken demonstration exists, include `Video/Assignment2_Demonstration.mp4`, verify duration and full decode, and check the four template items and both speakers against its actual content. Without it, label the handoff as software/report materials awaiting the human recording rather than a completed submission.
- [ ] Unzip into a new temporary location. Run `git log`, verify multiple real commits, run `mvn clean test package`, and check startup with the extracted artifact. Confirm no dependency on the development folder or external worktree metadata.
- [ ] Verify the Project 1 ZIP still exists unchanged and output the Project 2 archive path plus any concrete remaining human requirements. Do not automatically upload to Canvas or publish a repository.

## Plan self-review

- Coverage: Tasks 1-7 cover baseline, Derby, validation, querying, reading and import; Tasks 8-9 cover GUI and MVC; Task 10 covers desktop/runtime acceptance; Tasks 11-12 cover template, evidence, `.git`, and packaging.
- Contracts: Every DAO/service method used by later tasks is declared in Tasks 3, 5, and 7. Every view/controller request method is declared in Tasks 8-9. Use these exact names during execution; amend the plan explicitly if evidence requires a contract change.
- Review focus: stale responses and identity are tested in Task 8; filtered page clamping in Tasks 4/9; dirty dialogs and failures in Task 9; late import rollback in Task 7; second-process locks/schema rejection in Tasks 2/10.
- Boundary: Do not invent student reflections, percentages, remote URLs, video speech, or historical commits. These are explicit delivery inputs, not implementation omissions to conceal.
- Execution choice: Recommend inline implementation in this chat because tasks share one application file and strongly dependent contracts. Delegation is an optional user choice, not an instruction to launch agents now.
