import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class LegacyImportTest {
  @Test
  public void rejectsBase64ThatContainsMalformedUtf8() throws Exception {
    Path p = file("Legacy");
    String original = Files.readString(p);
    Files.writeString(p, original.replace(b("Legacy"), "/w=="));
    assertThrows(ValidationException.class, () -> service.previewImport(p));
    assertEquals(0, service.statistics().total());
  }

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

  static String b(String s) {
    return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
  }

  Path file(String title) throws Exception {
    Path p = temp.newFile().toPath();
    Files.writeString(
        p,
        "PAPERKB\t1\t43\n42\t"
            + b(title)
            + "\t"
            + b("Alice")
            + ","
            + b("Bob")
            + "\t2024\t"
            + b("Journal")
            + "\t"
            + b("研究\nSecond line")
            + "\t"
            + b("AI")
            + "\n");
    return p;
  }

  @Test
  public void importsActualFormatWithoutChangingSource() throws Exception {
    Path p = file("Legacy");
    byte[] original = Files.readAllBytes(p);
    ImportResult r = service.importPapers(service.previewImport(p));
    assertEquals(1, r.imported());
    Paper paper = service.search(PaperFilter.all(), 1, 20).papers().get(0);
    assertEquals(List.of("Alice", "Bob"), paper.metadata().authors());
    assertEquals("研究\nSecond line", paper.metadata().abstractText());
    assertNotEquals(42, paper.id());
    assertArrayEquals(original, Files.readAllBytes(p));
  }

  @Test
  public void repeatContentIsIdempotent() throws Exception {
    LegacyImportPreview p = service.previewImport(file("Legacy"));
    service.importPapers(p);
    assertTrue(service.importPapers(p).alreadyImported());
    assertEquals(1, service.statistics().total());
  }

  @Test
  public void duplicatePaperDoesNotOverwriteReadingState() throws Exception {
    Path p = file("Legacy");
    service.importPapers(service.previewImport(p));
    Paper paper = service.search(PaperFilter.all(), 1, 20).papers().get(0);
    service.setStatus(paper.id(), ReadingStatus.READ);
    Files.writeString(p, Files.readString(p) + "\n");
    ImportResult r = service.importPapers(service.previewImport(p));
    assertEquals(1, r.skipped());
    assertEquals(ReadingStatus.READ, service.find(paper.id()).orElseThrow().status());
  }

  @Test
  public void rejectsCorruptDataBeforeWriting() throws Exception {
    Path p = temp.newFile().toPath();
    Files.writeString(p, "PAPERKB\t1\t2\n1\t@@@\t@@@\t2024\t@@@\t@@@\t@@@\n");
    assertThrows(ValidationException.class, () -> service.previewImport(p));
    assertEquals(0, service.statistics().total());
  }

  @Test
  public void rejectsDuplicateIdsAndBadHeader() throws Exception {
    Path p = file("Legacy");
    String s = Files.readString(p);
    Files.writeString(p, s + s.lines().skip(1).findFirst().orElseThrow() + "\n");
    assertThrows(ValidationException.class, () -> service.previewImport(p));
    Files.writeString(p, "PAPERKB\t9\t1\n");
    assertThrows(ValidationException.class, () -> service.previewImport(p));
  }

  @Test
  public void rollsBackWholeImportAndHistory() throws Exception {
    PaperDraft bad =
        new PaperDraft("Bad", List.of("X".repeat(201)), 2024, "Journal", "Text", List.of("Tag"));
    LegacyImportPreview preview =
        new LegacyImportPreview(
            temp.getRoot().toPath(), "a".repeat(64), List.of(TestData.draft("First", 2024), bad));
    assertThrows(SQLException.class, () -> dao.importBatch(preview));
    assertEquals(0, dao.statistics().total());
    ImportResult r =
        dao.importBatch(
            new LegacyImportPreview(
                preview.source(), preview.sha256(), List.of(TestData.draft("Good", 2024))));
    assertEquals(1, r.imported());
  }
}
