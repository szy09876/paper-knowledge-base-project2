import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.time.*;
import java.util.List;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.logging.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;
import javax.swing.table.*;

/** Project 2 application. Types remain separate while sharing this source file. */
public final class Main {
    private Main() {}
    public static void main(String[] args) throws Exception {
        try (Database db = new Database(Path.of("data", "paperkb-db"))) {
            db.initialize();
            System.out.println("Embedded database initialized.");
        }
    }
}

// Domain snapshots do not expose mutable author/tag collections.
enum ReadingStatus {
    UNREAD("Unread"), READING("Reading"), READ("Read");
    private final String label;
    ReadingStatus(String label) { this.label=label; }
    @Override public String toString() { return label; }
}
record PaperDraft(String title, List<String> authors, int year, String journal,
                  String abstractText, List<String> tags) {
    PaperDraft { authors = authors == null ? List.of() : List.copyOf(authors);
                 tags = tags == null ? List.of() : List.copyOf(tags); }
}
record Paper(int id, PaperDraft metadata, ReadingStatus status, boolean favourite,
             Instant createdAt, Instant updatedAt) {}
record ReadingNote(int id, int paperId, String text, Instant createdAt, Instant updatedAt) {
    @Override public String toString() { return text.replace('\n',' '); }
}
record PaperFilter(String keyword, String author, Integer fromYear, Integer toYear,
                   String tag, ReadingStatus status, boolean favouritesOnly) {
    static PaperFilter all() { return new PaperFilter("","",null,null,"",null,false); }
}
record PaperPage(List<Paper> papers, int matchingCount, int page, int pageSize) {
    PaperPage { papers=List.copyOf(papers); }
}
record LibraryStatistics(int total, int unread, int reading, int read, int favourites) {}
class NotFoundException extends RuntimeException {
    NotFoundException(String message) { super(message); }
}
class ValidationException extends IllegalArgumentException {
    ValidationException(String message) { super(message); }
}
class StorageException extends RuntimeException {
    StorageException(String message, Throwable cause) { super(message,cause); }
}

// Database lifecycle: connections are scoped to operations, never global singletons.
final class Database implements AutoCloseable {
    private final String url;
    Database(Path directory) throws IOException {
        Path absolute=directory.toAbsolutePath().normalize();
        Files.createDirectories(absolute.getParent());
        url="jdbc:derby:"+absolute;
    }
    Connection connect() throws SQLException { return DriverManager.getConnection(url+";create=true"); }
    synchronized void initialize() throws SQLException {
        try(Connection c=connect()) {
            c.setAutoCommit(false);
            try {
                boolean versioned;
                try(ResultSet r=c.getMetaData().getTables(null,"APP","SCHEMA_INFO",new String[]{"TABLE"})) {versioned=r.next();}
                if(versioned) {
                    try(Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
                        if(!r.next() || r.getInt(1)!=1 || r.next()) throw new SQLException("Unsupported database schema version. Your database was not changed.");
                    }
                } else {
                    try(ResultSet r=c.getMetaData().getTables(null,"APP",null,new String[]{"TABLE"})) {
                        if(r.next()) throw new SQLException("Existing database has no valid schema version. Your database was not changed.");
                    }
                    String[] ddl={
                        "CREATE TABLE SCHEMA_INFO (VERSION INT NOT NULL)",
                        "INSERT INTO SCHEMA_INFO VALUES (1)",
                        "CREATE TABLE PAPERS (ID INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, TITLE VARCHAR(500) NOT NULL, PUBLICATION_YEAR INT NOT NULL, JOURNAL VARCHAR(500) NOT NULL, ABSTRACT_TEXT CLOB NOT NULL, READING_STATUS VARCHAR(12) DEFAULT 'UNREAD' NOT NULL CHECK (READING_STATUS IN ('UNREAD','READING','READ')), FAVOURITE SMALLINT DEFAULT 0 NOT NULL CHECK (FAVOURITE IN (0,1)), CREATED_AT TIMESTAMP NOT NULL, UPDATED_AT TIMESTAMP NOT NULL)",
                        "CREATE TABLE PAPER_AUTHORS (PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), AUTHOR_ORDER INT NOT NULL, AUTHOR_NAME VARCHAR(200) NOT NULL, PRIMARY KEY(PAPER_ID,AUTHOR_ORDER))",
                        "CREATE TABLE PAPER_TAGS (PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), TAG_KEY VARCHAR(600) NOT NULL, TAG_LABEL VARCHAR(200) NOT NULL, PRIMARY KEY(PAPER_ID,TAG_KEY))",
                        "CREATE TABLE READING_NOTES (ID INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), NOTE_TEXT CLOB NOT NULL, CREATED_AT TIMESTAMP NOT NULL, UPDATED_AT TIMESTAMP NOT NULL)",
                        "CREATE TABLE IMPORT_HISTORY (CONTENT_HASH CHAR(64) PRIMARY KEY, IMPORTED_AT TIMESTAMP NOT NULL, IMPORTED_COUNT INT NOT NULL, SKIPPED_COUNT INT NOT NULL)"
                    };
                    try(Statement s=c.createStatement()) {for(String sql:ddl) s.executeUpdate(sql);}
                }
                c.commit();
            } catch(SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }
    @Override public void close() throws SQLException {
        try { DriverManager.getConnection(url+";shutdown=true").close(); }
        catch(SQLException e) { if(!"08006".equals(e.getSQLState()) && !"XJ004".equals(e.getSQLState())) throw e; }
    }
}
