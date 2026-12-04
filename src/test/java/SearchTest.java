import static org.junit.Assert.*;

import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class SearchTest {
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
    db.close();
  }

  @Test
  public void treatsWildcardCharactersAsLiterals() throws Exception {
    int id = dao.insert(TestData.draft("100%_coverage!", 2024)).id();
    dao.insert(TestData.draft("100XXcoverage", 2024));
    PaperPage p = dao.search(new PaperFilter("%_", "", null, null, "", null, false), 1, 20);
    assertEquals(1, p.matchingCount());
    assertEquals(id, p.papers().get(0).id());
  }

  @Test
  public void combinesFiltersAndExactTagsWithoutDuplicates() throws Exception {
    dao.insert(
        new PaperDraft(
            "AI Learning",
            List.of("Alice", "ALICE Brown"),
            2024,
            "Journal",
            "Methods",
            List.of("AI", "Research")));
    dao.insert(
        new PaperDraft(
            "AI Learning", List.of("Alice"), 2025, "Journal", "Methods", List.of("AIs")));
    assertEquals(
        1,
        dao.search(new PaperFilter("learning", "alice", 2024, 2024, "ai", null, false), 1, 20)
            .matchingCount());
    assertEquals(
        0,
        dao.search(new PaperFilter("' OR 1=1 --", "", null, null, "", null, false), 1, 20)
            .matchingCount());
  }

  @Test
  public void pagesAndClampsAfterDeletion() throws Exception {
    for (int i = 0; i < 23; i++) dao.insert(TestData.draft("Paper " + i, 2024));
    PaperPage a = dao.search(PaperFilter.all(), 1, 20), b = dao.search(PaperFilter.all(), 2, 20);
    assertEquals(20, a.papers().size());
    assertEquals(3, b.papers().size());
    assertTrue(a.papers().get(19).id() > b.papers().get(0).id());
    for (Paper p : b.papers()) dao.delete(p.id());
    assertEquals(1, dao.search(PaperFilter.all(), 2, 20).page());
  }

  @Test
  public void emptyLibraryAndStatistics() throws Exception {
    assertEquals(new LibraryStatistics(0, 0, 0, 0, 0), dao.statistics());
    assertEquals(1, dao.search(PaperFilter.all(), 3, 20).page());
    assertThrows(IllegalArgumentException.class, () -> dao.search(PaperFilter.all(), 0, 20));
  }
}
