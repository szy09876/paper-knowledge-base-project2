# Paper Knowledge Base Project 2

A Java desktop library for paper metadata, reading progress, favourites, and research notes. This extends the submitted Project 1 topic and data model with Swing and an Apache Derby Embedded database.

GitHub repository: https://github.com/szy09876/paper-knowledge-base-project2

## Requirements and startup

- JDK 17 or later; development verification uses JDK 21.
- Apache Maven 3.6 or later. The first build needs access to Maven repositories to resolve the pinned dependencies.
- A desktop session for the GUI. No database server, account, schema script, or manual driver setup is required.

From the project root:

```text
mvn clean test package
java -jar target/paper-knowledge-base-2.0.0.jar
```

Alternatively, after compiling:

```text
mvn exec:java
```

`run.bat` builds and launches the application on Windows. The shaded JAR includes Derby and its driver service metadata. Always launch from the same project directory to use the same library.

## Using the library

Add a paper, select it in the table, and use the detail actions to edit metadata, delete with confirmation, set reading status, or toggle its favourite flag. The Reading notes tab supports adding, editing, deleting, and reading complete notes. All successful changes persist automatically.

Search combines keyword, author, tag, year range, reading status, and favourite filters with AND. Keyword searches title and abstract; keyword and author use case-insensitive literal substring matching. `%` and `_` are literal characters. Tags match exactly, ignoring case. Year boundaries are inclusive. Clear Filters returns to the whole library. Pages contain twenty papers ordered by descending ID; column sorting applies within the current page.

Required metadata: title, authors, year, journal, abstract, and tags. Authors and tags use CSV entries: separate labels with commas and quote a label that contains a comma, such as `"Ng, Alice", Bob Smith`. Within a quoted label, double quotes are escaped as `""`. Editing existing data automatically preserves these delimiters and embedded line breaks. Years range from 1900 to the current year. Limits: title/journal 500 characters; each author/tag 200 characters; at most 50 authors/tags; abstract 20,000 characters; note 10,000 characters. Invalid input keeps the editor draft available for correction. Cancel/Escape asks before discarding changes.

## Importing Project 1

Choose Import Project 1 and select the original UTF-8 `papers.tsv` file. The file must contain the `PAPERKB` version-1 header and the original Base64 fields. Review the record-count confirmation before importing.

Import validates the entire file before writing, then imports in one transaction. New database IDs are assigned; imported papers start Unread, without favourites or notes. A previously imported file hash is not imported again. Matching normalized title, ordered authors, year, and journal are treated as duplicates, preserving existing records and reading information. The result reports added/skipped counts. The source file is never changed.

## Database and backup

The application automatically creates `data/paperkb-db` under the working directory. Close the application before copying the entire `data` directory for backup. Use one running application per database directory. Another process holding the same database produces a startup error; do not delete lock files while a process is using the library.

Diagnostic logs are written to `logs/`; Derby may write `derby.log`. These runtime files are excluded from source control and submission archives.

## Code and design

All application types are in `src/main/java/Main.java` as requested. Separate types implement immutable domain snapshots, `PaperDao`/`DerbyPaperDao`, `PaperService`, `LibraryController`, and Swing views. SQL is confined to the database/DAO layer. MVC, DAO, and Swing table-model observer notifications are used for real responsibilities. See `docs/ARCHITECTURE.md`.

Tests remain separate under `src/test/java`. JUnit 4 tests cover real Derby persistence, transactions, search, business validation, imports, and controller request ordering. Run the explicit desktop tests in a real desktop session:

```text
mvn -Pgui-tests test
```

Desktop tests open and close test windows and use isolated temporary databases. The default Maven test command excludes this Headful category. See `docs/VERIFICATION.md` for actual results rather than assuming every environment has a desktop.

## Submission materials

The local Git repository records genuine development increments and corrections. `docs/AI_USAGE_LOG.md` distinguishes AI implementation from student input. `docs/UI_REVISIONS.md` links actual UI corrections and tests. `docs/DEMO_SCRIPT.md` provides a recording script.

Students' own report sections 1.2/2.2, confirmed contribution percentages, and the final video with both students speaking remain student inputs. The current materials package is not a claim that these items have been completed.
