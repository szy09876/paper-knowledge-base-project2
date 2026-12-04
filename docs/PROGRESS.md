# Execution ledger

Plan: docs/superpowers/plans/2026-12-04-paper-knowledge-base-project2.md

Execution authorized: user said "按计划直接开发". Inline implementation, no per-task delegation.

Ruling: Use the already approved independent Project2 repository and a feature branch; no linked worktree is necessary because the submitted project needs an ordinary self-contained .git directory. Project 1 remains untouched. Cost if wrong: additional checkout separation is not provided, but this repository has no unrelated product edits.

Ruling: Use this portable tracked ledger rather than Bash-only task scripts on Windows. Each task records tests and commits here. Cost if wrong: helper-script automatic bookkeeping is replaced by explicit evidence.

Preflight interfaces: Tasks 2/3 use PaperDraft/Paper consistently; Tasks 3/4/6/7 grow PaperDao atomically; Tasks 5/6/7 grow PaperService; Tasks 8/9 connect view and controller; Tasks 10/12 use the same executable JAR and Maven entry point. No unresolved contract conflict.

Task 1: complete — b52d2f0; Maven baseline package and CUI exit passed. Original SHA-256 recorded.
Task 2: complete — ce64af7; missing model/database compilation RED, then PaperModelTest and DatabaseTest GREEN (3 tests).
Task 3: complete — 1ef6f0d; missing DAO RED, then all 9 tests GREEN. Atomic parent/child rollback and disk reopening verified.
Task 4: complete — ce6b58f; SQL filtering, literal wildcards, exact tags, 23-row pagination/clamping, statistics GREEN (13 cumulative tests).
Task 5: complete — 1e5fd81; required fields, year limits, length, tags, invalid edits GREEN (21 cumulative tests).
Task 6: complete — 1cf8b1b; reading, favourites, notes ownership/deletion and disk reopen GREEN (27 cumulative tests).
Task 7: complete — acf618c; actual TSV, repeated import, duplicate preservation, corrupt IDs/Base64, full rollback GREEN (33 cumulative tests).
Task 8: complete — 71952a2; asynchronous view/controller and six request-order/identity/failure/page tests GREEN (39 cumulative tests).
Task 9: complete — 91e3f3b; desktop editor and full GUI workflow tests GREEN. Follow-up real UI fixes cd23017 (full note preview) and 6a0b3f2 (wrapped errors) include regression checks. Screenshot capture uses actual Swing component printing because another application covered the window; no unrelated desktop content is used in project evidence.
Task 10: complete — 3bddfac; automatic schema, unsupported/unversioned DB, independent lifecycle, second-JVM lock passed. Shaded JAR database persistence and visible startup/clean close passed in an isolated working directory.
Task 11: in progress — actual template technical slots filled and all four Word-rendered pages inspected. README, architecture, UI review and demo script written. Student-authored sections, GitHub URL, actual contributions and spoken video remain human inputs.
Task 12: in progress — allowlist packager written; archive roundtrip verification follows final fixes.

User confirmed no GitHub repository yet and no Project 2 contribution split yet. Preserve these as pending human inputs, not completed compliance items.

Observed compilation issue: wildcard java.security/java.sql imports made Timestamp ambiguous. Narrowed security imports; build and DAO tests then passed. This is actual AI-generated compile-defect evidence, not a fabricated historical defect.

Final review: independent read-only reviewer examined b52d2f0..3bddfac. Critical selection/action mismatch, pending-read shutdown race, lossy comma-label editor, and malformed UTF-8 import findings accepted. All four received regression tests; the initial run had four actual assertion failures (plus the missing shutdown-gate API), followed by 53/53 GREEN after fixes. Detail failure now clears old action target; table restoration follows highlighted paper ID; closing waits for reads/writes and only shuts down executor after database closure; CSV labels round-trip; import rejects malformed UTF-8.

Final: minor (deferred): note deletion dialog says selected note without an ID/excerpt. Selection remains visible and deletion requires confirmation. This is a small confirmation-copy improvement, not a data-integrity failure.

Final: Ruling: review declined to judge students' contributions/reflections, GitHub publication and final spoken demonstration. Retain these as explicit human delivery requirements in SUBMISSION_STATUS.md; do not fabricate them. Cost if wrong: the package is incomplete for final submission until the students supply these items.

Ruling: use native Microsoft Word read-only PDF export for report rendering because packaged LibreOffice is absent. Actual exported page PNGs inspected; unrelated OOXML parts preserved byte-for-byte. Cost if wrong: rendering on other Word processors may vary; the original template is retained unchanged.
