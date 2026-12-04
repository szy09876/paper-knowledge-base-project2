import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class PaperServiceTest {
  @Rule public TemporaryFolder temp = new TemporaryFolder();
  Database db;
  PaperService service;

  @Before
  public void setup() throws Exception {
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    service =
        new PaperService(
            new DerbyPaperDao(db),
            Clock.fixed(Instant.parse("2026-12-04T00:00:00Z"), ZoneOffset.UTC));
  }

  @After
  public void close() throws Exception {
    db.close();
  }

  @Test
  public void rejectsFutureYearWithoutWriting() {
    assertThrows(ValidationException.class, () -> service.add(TestData.draft("Future", 2027)));
    assertEquals(0, service.statistics().total());
  }

  @Test
  public void rejectsRequiredBlankFields() {
    assertThrows(
        ValidationException.class,
        () ->
            service.add(
                new PaperDraft(" ", List.of("Alice"), 2024, "Journal", "Text", List.of("Tag"))));
  }

  @Test
  public void rejectsEmptyAuthorAndTooManyTags() {
    assertThrows(
        ValidationException.class,
        () ->
            service.add(
                new PaperDraft(
                    "Title", List.of("Alice", ""), 2024, "Journal", "Text", List.of("Tag"))));
    assertThrows(
        ValidationException.class,
        () ->
            service.add(
                new PaperDraft(
                    "Title",
                    List.of("Alice"),
                    2024,
                    "Journal",
                    "Text",
                    Collections.nCopies(51, "Tag"))));
  }

  @Test
  public void acceptsMaximumAndRejectsOverflow() {
    service.add(TestData.draft("X".repeat(500), 1900));
    assertThrows(
        ValidationException.class, () -> service.add(TestData.draft("X".repeat(501), 2024)));
  }

  @Test
  public void trimsAndDeduplicatesTags() {
    Paper p =
        service.add(
            new PaperDraft(
                "  Title  ",
                List.of(" Alice "),
                2026,
                " Journal ",
                " Text ",
                List.of("AI", " ai ")));
    assertEquals("Title", p.metadata().title());
    assertEquals(List.of("AI"), p.metadata().tags());
  }

  @Test
  public void rejectsReversedYearRange() {
    assertThrows(
        ValidationException.class,
        () -> service.search(new PaperFilter("", "", 2025, 2024, "", null, false), 1, 20));
  }

  @Test
  public void invalidEditDoesNotChangeStoredRecord() {
    Paper p = service.add(TestData.draft("Keep", 2024));
    assertThrows(ValidationException.class, () -> service.edit(p.id(), TestData.draft("", 2024)));
    assertEquals("Keep", service.find(p.id()).orElseThrow().metadata().title());
  }

  @Test
  public void rejectsMissingTargets() {
    assertThrows(NotFoundException.class, () -> service.edit(42, TestData.draft("Missing", 2024)));
  }
}
