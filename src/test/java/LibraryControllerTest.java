import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class LibraryControllerTest {
  @Test
  public void selectionFailureClearsPreviousActionTarget() {
    Paper first = service.add(TestData.draft("First", 2024));
    controller.select(first.id());
    background.all();
    assertNotNull(view.detail);
    PaperService broken =
        new PaperService(new DerbyPaperDao(db), Clock.systemUTC()) {
          @Override
          Optional<Paper> find(int id) {
            throw new StorageException("Read failed", null);
          }
        };
    controller = new LibraryController(broken, view, background, Runnable::run);
    controller.select(first.id() + 1);
    assertNull("Old paper must cease to be actionable immediately", view.detail);
    background.all();
    assertNull(view.detail);
    assertEquals("Read failed", view.error);
  }

  @Test
  public void closeWaitsForReadsAndThenRejectsNewRequests() {
    controller.refresh();
    assertFalse(controller.beginClose());
    background.all();
    assertTrue(controller.beginClose());
    controller.refresh();
    assertEquals(0, background.tasks.size());
    controller.cancelClose();
    controller.refresh();
    assertEquals(1, background.tasks.size());
    background.all();
  }

  @Rule public TemporaryFolder temp = new TemporaryFolder();
  Database db;
  PaperService service;
  QueueExecutor background;
  View view;
  LibraryController controller;

  static class QueueExecutor implements Executor {
    List<Runnable> tasks = new ArrayList<>();

    public void execute(Runnable r) {
      tasks.add(r);
    }

    void run(int index) {
      tasks.remove(index).run();
    }

    void all() {
      while (!tasks.isEmpty()) run(0);
    }
  }

  static class View implements LibraryView {
    LibrarySnapshot snapshot;
    PaperDetail detail;
    String error = "", message = "";
    boolean busy;

    public void showLibrary(LibrarySnapshot s) {
      snapshot = s;
    }

    public void showDetail(PaperDetail p) {
      detail = p;
    }

    public void clearDetail() {
      detail = null;
    }

    public void showError(String m) {
      error = m;
    }

    public void showBusy(boolean b) {
      busy = b;
    }

    public void showMessage(String m) {
      message = m;
    }
  }

  @Before
  public void setup() throws Exception {
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    service = new PaperService(new DerbyPaperDao(db), Clock.systemUTC());
    background = new QueueExecutor();
    view = new View();
    controller = new LibraryController(service, view, background, Runnable::run);
  }

  @After
  public void close() throws Exception {
    db.close();
  }

  @Test
  public void ignoresSearchThatCompletesAfterNewerSearch() {
    service.add(TestData.draft("First", 2024));
    service.add(TestData.draft("Second", 2024));
    controller.search(new PaperFilter("First", "", null, null, "", null, false), 1);
    controller.search(new PaperFilter("Second", "", null, null, "", null, false), 1);
    background.run(1);
    background.run(0);
    assertEquals("Second", view.snapshot.page().papers().get(0).metadata().title());
    assertFalse(view.busy);
  }

  @Test
  public void ignoresDetailForPreviousSelection() {
    int first = service.add(TestData.draft("First", 2024)).id(),
        second = service.add(TestData.draft("Second", 2024)).id();
    controller.select(first);
    controller.select(second);
    background.run(1);
    background.run(0);
    assertEquals(second, view.detail.paper().id());
  }

  @Test
  public void clearsDetailWhenSelectionDisappears() {
    int id = service.add(TestData.draft("First", 2024)).id();
    controller.select(id);
    background.all();
    service.delete(id);
    controller.refresh();
    background.all();
    assertNull(view.detail);
  }

  @Test
  public void showsReadFailureInsteadOfEmptyLibrary() throws Exception {
    PaperService broken =
        new PaperService(new DerbyPaperDao(db), Clock.systemUTC()) {
          @Override
          PaperPage search(PaperFilter f, int p, int s) {
            throw new StorageException("Database unavailable", null);
          }
        };
    controller = new LibraryController(broken, view, background, Runnable::run);
    controller.refresh();
    background.all();
    assertEquals("Database unavailable", view.error);
    assertNull(view.snapshot);
  }

  @Test
  public void mutationRetainsFilterAndClampsPage() {
    for (int i = 0; i < 21; i++) service.add(TestData.draft("Matching " + i, 2024));
    PaperFilter filter = new PaperFilter("Matching", "", null, null, "", null, false);
    controller.search(filter, 2);
    background.all();
    int id = view.snapshot.page().papers().get(0).id();
    controller.delete(id);
    background.all();
    assertEquals(1, view.snapshot.page().page());
    assertEquals(20, view.snapshot.page().matchingCount());
  }

  @Test
  public void failedWriteDoesNotInvokeSuccess() {
    boolean[] success = {false};
    controller.add(TestData.draft("", 2024), () -> success[0] = true, e -> view.error = e);
    assertTrue(controller.hasPendingWrite());
    background.all();
    assertFalse(success[0]);
    assertFalse(controller.hasPendingWrite());
    assertTrue(view.error.contains("Title"));
  }
}
