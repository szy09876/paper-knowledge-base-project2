# Project 2 Verification

All checks below were performed by Codex in the local workspace on 2026-12-04. They do not represent separate student testing.

## Environment

- Windows 11 desktop session.
- Temurin OpenJDK 21.0.12.1; source target Java 17.
- Maven 3.10.0.
- Apache Derby Embedded 10.16.1.1, JDBC.
- JUnit 4.13.2; Surefire 3.5.2.

## Commands and observed results

| Check | Result |
| --- | --- |
| Project 1 `mvn clean package` and menu/exit | Passed; baseline source SHA-256 retained in PROJECT1_BASELINE.md |
| `mvn -Pgui-tests test` after final review corrections | 53 tests, 0 failures, 0 errors, 0 skipped |
| Default `mvn clean test package` before final review | Passed; 42 non-headful cases at that stage; final tree contains 45 non-headful cases |
| Real Swing editor tests | Passed: invalid year correction, cancel, refused discard, failed storage/retry, long error wrapping, lossless author/tag CSV |
| Real GUI workflow | Passed: add, edit, favourite, reading state, notes/preview, filter/clear, cancelled deletion, table selection/refresh identity |
| Derby aggregate operations | Passed: ordered authors, Unicode, abstract, metadata, delete cleanup, rollback after child failure, disk reopen |
| Legacy import | Passed: original format, unchanged source, replay, duplicate preservation, corrupt encoding/IDs, whole-import rollback; malformed UTF-8 rejects before writes |
| Second JVM lock probe | Passed: concurrent embedded database ownership refused |
| Packaged dependency probe | `PACKAGED_PERSISTENCE_OK` from the shaded JAR in an isolated working directory |
| Packaged GUI start/close | `JAR_STARTUP_AND_CLEAN_CLOSE_OK: Paper Knowledge Base | Project 2` |
| Report OOXML preservation | All template ZIP parts except word/document.xml remain byte-for-byte identical |
| Report rendering | Packaged renderer lacked LibreOffice; native Word exported reference/final read-only to PDF. PDFium rendered pages; all 4 final pages inspected |

`mvn -Pgui-tests clean test package` is the combined final gate. Its actual Surefire summary and archive roundtrip result are retained in the final handoff log. Test fixtures create isolated temporary databases. Checked source and submission exclude these databases, application logs and cached build output.

The final combined gate passed 53/53 cases (45 non-headful and 8 headful), with zero failures, errors, or skips. The updated packaged-startup check also passed after the shutdown safety correction; it handles the legitimate pending-operation close message before retrying a clean close.

## Archive roundtrip

The materials ZIP was extracted to a new temporary ProjectSource directory. `git fsck --no-reflogs` completed without reported integrity problems and the extracted Git worktree was clean. `mvn -Pgui-tests clean test package` in the extracted project passed all 53 tests. The extracted project's `tools/check_packaged_app.ps1` then printed `PACKAGED_PERSISTENCE_OK`, `JAR_STARTUP_AND_CLEAN_CLOSE_OK`, and the wrapper printed `EXTRACTED_BUILD_AND_RUNTIME_OK`.

The final ledger update changes documentation only. Source, dependencies, tests, and standalone JAR are the same as the archive-roundtrip-verified version. The final archive is regenerated to include this record and its commit, then checked for ZIP integrity and required entries.

## Actual regression evidence

- `GuiSmokeTest.longStorageErrorFitsEditorWidth` failed before the width correction; fixed in `6a0b3f2`.
- `GuiWorkflowTest.refreshAndChangedTableSelectionKeepSameActionTarget` failed before the final identity correction.
- `LibraryControllerTest.selectionFailureClearsPreviousActionTarget` failed before stale detail removal.
- `GuiSmokeTest.editingTitlePreservesCommaQuoteAndNewlineLabels` failed before lossless list editing.
- `LegacyImportTest.rejectsBase64ThatContainsMalformedUtf8` failed before strict decoder use.
- `LibraryControllerTest.closeWaitsForReadsAndThenRejectsNewRequests` verifies the shutdown gate and recovery after cancelled close.

## Known minor and delivery limitations

The note deletion confirmation uses generic selected-note wording rather than an excerpt/ID; it still requires explicit confirmation. Column sorting applies to the current twenty-row page, documented in README.

Human delivery requirements remain: actual contributions, student-authored report sections 1.2/2.2, and final Project 2 demonstration with both members speaking. No Canvas upload has occurred.

## GitHub handoff on 2026-12-11

The user supplied https://github.com/szy09876/paper-knowledge-base-project2 . The empty remote was checked before publishing the existing feature/project2 history without rewriting commits. Git confirmed the new remote branch and configured upstream tracking. The repository URL was added to README and the report cover. This handoff changes documentation only; application code, dependencies, tests, and the executable JAR remain as previously verified.
