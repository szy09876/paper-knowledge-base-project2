import static org.junit.Assert.*;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class DerbyPaperDaoTest {
  @Rule public TemporaryFolder temp = new TemporaryFolder();
  Database db;
  DerbyPaperDao dao;

  @Before
  public void setup() throws Exception {
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    dao = new DerbyPaperDao(db);
  }

  @After
  public void close() throws Exception {
    if (db != null) db.close();
  }

  @Test
  public void insertsAndReadsCompletePaper() throws Exception {
    PaperDraft d =
        new PaperDraft(
            "研究 O'Brien",
            List.of("Zoe", "Alice"),
            2024,
            "Journal",
            "First\nSecond",
            List.of("AI", "教育"));
    Paper p = dao.insert(d);
    assertEquals(d, dao.findById(p.id()).orElseThrow().metadata());
    assertEquals(ReadingStatus.UNREAD, p.status());
    assertFalse(p.favourite());
  }

  @Test
  public void updatesAuthorsAndTags() throws Exception {
    Paper p = dao.insert(TestData.draft("Old", 2024));
    PaperDraft d =
        new PaperDraft(
            "New", List.of("One", "Two"), 2025, "New Journal", "New abstract", List.of("New"));
    dao.updateMetadata(p.id(), d);
    assertEquals(d, dao.findById(p.id()).orElseThrow().metadata());
  }

  @Test
  public void deletesAggregateWithoutOrphans() throws Exception {
    int id = dao.insert(TestData.draft("Delete", 2024)).id();
    assertTrue(dao.delete(id));
    assertTrue(dao.findById(id).isEmpty());
    try (Connection c = db.connect();
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery("SELECT COUNT(*) FROM PAPER_AUTHORS")) {
      r.next();
      assertEquals(0, r.getInt(1));
    }
    assertFalse(dao.delete(id));
  }

  @Test
  public void returnsEmptyForMissingPaper() throws Exception {
    assertTrue(dao.findById(999).isEmpty());
  }

  @Test
  public void rollsBackParentWhenChildFails() throws Exception {
    PaperDraft d =
        new PaperDraft(
            "Rollback", List.of("a".repeat(201)), 2024, "Journal", "Abstract", List.of("Tag"));
    assertThrows(SQLException.class, () -> dao.insert(d));
    try (Connection c = db.connect();
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery("SELECT COUNT(*) FROM PAPERS")) {
      r.next();
      assertEquals(0, r.getInt(1));
    }
  }

  @Test
  public void keepsDataAcrossReopen() throws Exception {
    Paper p = dao.insert(TestData.draft("Persisted", 2024));
    db.close();
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    dao = new DerbyPaperDao(db);
    assertEquals("Persisted", dao.findById(p.id()).orElseThrow().metadata().title());
  }
}
