import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class ReadingWorkflowTest {
  @Rule public TemporaryFolder temp = new TemporaryFolder();
  Database db;
  DerbyPaperDao dao;
  PaperService service;

  @Before
  public void setup() throws Exception {
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    dao = new DerbyPaperDao(db);
    service = new PaperService(dao, Clock.systemUTC());
  }

  @After
  public void close() throws Exception {
    db.close();
  }

  @Test
  public void persistsStatusFavouriteAndNoteAcrossReopen() throws Exception {
    int id = service.add(TestData.draft("Read this", 2024)).id();
    service.setStatus(id, ReadingStatus.READING);
    service.setFavourite(id, true);
    ReadingNote n = service.addNote(id, "Insight");
    service.editNote(id, n.id(), "New insight");
    db.close();
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    dao = new DerbyPaperDao(db);
    assertEquals(ReadingStatus.READING, dao.findById(id).orElseThrow().status());
    assertTrue(dao.findById(id).orElseThrow().favourite());
    assertEquals("New insight", dao.notes(id).get(0).text());
    assertEquals(new LibraryStatistics(1, 0, 1, 0, 1), dao.statistics());
  }

  @Test
  public void cannotEditOrDeleteNoteThroughAnotherPaper() throws Exception {
    int a = service.add(TestData.draft("A", 2024)).id(),
        b = service.add(TestData.draft("B", 2024)).id();
    ReadingNote n = service.addNote(a, "Keep");
    assertThrows(NotFoundException.class, () -> service.editNote(b, n.id(), "Wrong"));
    assertFalse(service.deleteNote(b, n.id()));
    assertEquals("Keep", service.notes(a).get(0).text());
  }

  @Test
  public void rejectsBlankOverlongAndMissingParentNotes() {
    int id = service.add(TestData.draft("Title", 2024)).id();
    assertThrows(ValidationException.class, () -> service.addNote(id, " "));
    assertThrows(ValidationException.class, () -> service.addNote(id, "X".repeat(10001)));
    assertThrows(NotFoundException.class, () -> service.addNote(999, "Note"));
  }

  @Test
  public void editingMetadataPreservesReadingAndNotes() {
    int id = service.add(TestData.draft("Old", 2024)).id();
    service.setStatus(id, ReadingStatus.READ);
    service.setFavourite(id, true);
    service.addNote(id, "Note");
    service.edit(id, TestData.draft("New", 2025));
    assertEquals(ReadingStatus.READ, service.find(id).orElseThrow().status());
    assertEquals(1, service.notes(id).size());
    assertTrue(service.find(id).orElseThrow().favourite());
  }

  @Test
  public void deletePaperRemovesNotes() {
    int id = service.add(TestData.draft("Delete", 2024)).id();
    service.addNote(id, "Note");
    service.delete(id);
    assertTrue(service.notes(id).isEmpty());
  }

  @Test
  public void canDeleteNotesAndFilterFavourites() {
    int id = service.add(TestData.draft("Title", 2024)).id();
    ReadingNote n = service.addNote(id, "Note");
    assertTrue(service.deleteNote(id, n.id()));
    assertTrue(service.notes(id).isEmpty());
    service.setFavourite(id, true);
    assertEquals(
        1,
        service.search(new PaperFilter("", "", null, null, "", null, true), 1, 20).matchingCount());
  }
}
