# Project 2 Architecture

## Application boundaries

```mermaid
flowchart LR
    Main --> Database
    Main --> LibraryController
    LibraryFrame --> LibraryController
    LibraryController --> PaperService
    PaperService --> PaperDao
    DerbyPaperDao -. implements .-> PaperDao
    DerbyPaperDao --> Database
    PaperService --> LegacyPaperReader
    LibraryFrame --> PaperTableModel
    PaperTableModel -. table model notifications .-> JTable
    Database --> Derby[(Derby Embedded)]
```

`Main` composes dependencies, initializes Derby off the event dispatch thread, and opens the desktop UI on that thread. `LibraryFrame` collects input and renders state. `LibraryController` runs service calls in a single background executor, schedules UI updates on the event dispatch thread, and rejects obsolete search/detail responses. Pending writes prevent conflicting saves and unsafe shutdown.

`PaperService` validates metadata, years, lists, filters, notes, and import previews. It depends on the `PaperDao` interface. `DerbyPaperDao` binds SQL values, maps rows into immutable records, and scopes each aggregate operation to one connection/transaction. `Database` owns schema creation/version checking and shutdown, not a mutable global connection. `LegacyPaperReader` parses the unchanged Project 1 format before import.

## Patterns and OOP

| Pattern or concept | Actual implementation |
| --- | --- |
| MVC | LibraryFrame and dialogs present state; LibraryController coordinates requests; domain records and PaperService represent data and rules |
| DAO | PaperDao storage contract; DerbyPaperDao implements JDBC persistence |
| Observer | PaperTableModel extends AbstractTableModel and sends table change notifications to JTable |
| Encapsulation | Records copy author/tag/page/note lists; private service/DAO dependencies |
| Abstraction and polymorphism | PaperService uses PaperDao; Swing views use LibraryView callbacks |
| Inheritance | DraftEditor owns shared editor state; PaperEditorDialog and NoteEditorDialog specialize forms; PaperTableModel extends the Swing table abstraction |

## Schema

```mermaid
erDiagram
    PAPERS ||--|{ PAPER_AUTHORS : has
    PAPERS ||--|{ PAPER_TAGS : has
    PAPERS ||--o{ READING_NOTES : has
    PAPERS {
        int ID PK
        varchar TITLE
        int PUBLICATION_YEAR
        varchar JOURNAL
        clob ABSTRACT_TEXT
        varchar READING_STATUS
        smallint FAVOURITE
        timestamp CREATED_AT
        timestamp UPDATED_AT
    }
    PAPER_AUTHORS {
        int PAPER_ID FK
        int AUTHOR_ORDER
        varchar AUTHOR_NAME
    }
    PAPER_TAGS {
        int PAPER_ID FK
        varchar TAG_KEY
        varchar TAG_LABEL
    }
    READING_NOTES {
        int ID PK
        int PAPER_ID FK
        clob NOTE_TEXT
        timestamp CREATED_AT
        timestamp UPDATED_AT
    }
    IMPORT_HISTORY {
        char CONTENT_HASH PK
        timestamp IMPORTED_AT
        int IMPORTED_COUNT
        int SKIPPED_COUNT
    }
    SCHEMA_INFO {
        int VERSION
    }
```

Paper metadata and author/tag replacement are atomic. Paper deletion removes notes and child rows in one transaction. Import includes both paper writes and its content-hash history record in the same transaction, so a late failure leaves neither partial records nor an incorrect completed-import marker.

Search shares parameterized predicates between matching-count and page queries. `EXISTS` prevents child tables from duplicating papers. A serializable transaction keeps a page's count and rows consistent. Page ordering is `ID DESC`; global statistics are explicitly separate from the filtered count.
