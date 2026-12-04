import static org.junit.Assert.*;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.*;
import org.junit.experimental.categories.Category;
import org.junit.rules.TemporaryFolder;

@Category(Headful.class)
public class GuiWorkflowTest {
  @Test
  public void refreshAndChangedTableSelectionKeepSameActionTarget() throws Exception {
    int a = service.add(TestData.draft("Paper A", 2024)).id(),
        b = service.add(TestData.draft("Paper B", 2024)).id();
    LibraryControllerTest.QueueExecutor controlled = new LibraryControllerTest.QueueExecutor();
    LibraryController[] c = {null};
    edt(
        () -> {
          frame.dispose();
          frame = new LibraryFrame();
          c[0] = new LibraryController(service, frame, controlled, Runnable::run);
          frame.attach(c[0], frame::dispose);
          frame.setVisible(true);
          c[0].refresh();
          controlled.all();
          frame.table.setRowSelectionInterval(1, 1);
          controlled.all();
          assertEquals(a, frame.current.paper().id());
          c[0].refresh();
          frame.table.setRowSelectionInterval(0, 0);
          controlled.run(0);
          controlled.all();
          int highlighted =
              frame
                  .model
                  .paperAt(frame.table.convertRowIndexToModel(frame.table.getSelectedRow()))
                  .id();
          assertEquals(b, highlighted);
          assertEquals(highlighted, frame.current.paper().id());
          assertTrue(frame.editButton.isEnabled());
          return null;
        });
  }

  @Rule public TemporaryFolder temp = new TemporaryFolder();
  Database db;
  PaperService service;
  LibraryFrame frame;
  ExecutorService worker;

  static <T> T edt(Callable<T> action) throws Exception {
    AtomicReference<T> result = new AtomicReference<>();
    AtomicReference<Throwable> error = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          try {
            result.set(action.call());
          } catch (Throwable e) {
            error.set(e);
          }
        });
    if (error.get() != null) throw new AssertionError(error.get());
    return result.get();
  }

  static void waitFor(Callable<Boolean> condition) throws Exception {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
    while (System.nanoTime() < end) {
      if (edt(condition)) return;
      Thread.sleep(40);
    }
    fail("Timed out waiting for GUI state");
  }

  static <T extends Window> T visible(Class<T> type) {
    for (Window w : Window.getWindows())
      if (type.isInstance(w) && w.isShowing()) return type.cast(w);
    return null;
  }

  @Before
  public void start() throws Exception {
    assertFalse(GraphicsEnvironment.isHeadless());
    db = new Database(temp.getRoot().toPath().resolve("db"));
    db.initialize();
    service = new PaperService(new DerbyPaperDao(db), Clock.systemUTC());
    worker = Executors.newSingleThreadExecutor();
    edt(
        () -> {
          Ui.configureAppearance();
          frame = new LibraryFrame();
          LibraryController controller =
              new LibraryController(service, frame, worker, SwingUtilities::invokeLater);
          frame.attach(controller, frame::dispose);
          frame.setVisible(true);
          controller.refresh();
          return null;
        });
    waitFor(() -> frame.addButton.isEnabled());
  }

  @After
  public void stop() throws Exception {
    edt(
        () -> {
          for (Window w : Window.getWindows()) w.dispose();
          return null;
        });
    worker.shutdown();
    worker.awaitTermination(15, TimeUnit.SECONDS);
    db.close();
  }

  private void click(JButton button) {
    SwingUtilities.invokeLater(button::doClick);
  }

  @Test
  public void operatesRealSwingLibraryAndPersistsUserActions() throws Exception {
    assertFalse(edt(() -> frame.editButton.isEnabled()));
    click(frame.addButton);
    waitFor(() -> visible(PaperEditorDialog.class) != null);
    PaperEditorDialog editor = edt(() -> visible(PaperEditorDialog.class));
    edt(
        () -> {
          editor.titleField.setText("Artificial Intelligence in Education");
          editor.authorsField.setText("Alice Chen, Bob Smith");
          editor.yearField.setText("2024");
          editor.journalField.setText("Journal of Educational Technology");
          editor.tagsField.setText("AI, Education");
          editor.abstractField.setText(
              "A study of AI-assisted learning.\nThe paper compares classroom research methods.");
          editor.saveButton.doClick();
          return null;
        });
    waitFor(
        () ->
            !editor.isDisplayable()
                && frame.model.getRowCount() == 1
                && frame.addButton.isEnabled());
    edt(
        () -> {
          frame.setSize(1280, 720);
          frame.validate();
          assertTrue("Table must occupy usable width", frame.table.getWidth() > 450);
          return null;
        });
    edt(
        () -> {
          frame.table.setRowSelectionInterval(0, 0);
          return null;
        });
    waitFor(() -> frame.current != null && frame.editButton.isEnabled());
    click(frame.favouriteButton);
    waitFor(
        () ->
            frame.current != null
                && frame.current.paper().favourite()
                && frame.applyStatus.isEnabled());
    edt(
        () -> {
          frame.readingStatus.setSelectedItem(ReadingStatus.READING);
          frame.applyStatus.doClick();
          return null;
        });
    waitFor(
        () ->
            frame.current != null
                && frame.current.paper().status() == ReadingStatus.READING
                && frame.addNoteButton.isEnabled());
    click(frame.addNoteButton);
    waitFor(() -> visible(NoteEditorDialog.class) != null);
    NoteEditorDialog note = edt(() -> visible(NoteEditorDialog.class));
    edt(
        () -> {
          note.text.setText("Compare the methods with our university reading list.");
          note.saveButton.doClick();
          return null;
        });
    waitFor(
        () ->
            !note.isDisplayable()
                && frame.current != null
                && frame.current.notes().size() == 1
                && frame.editButton.isEnabled());
    edt(
        () -> {
          frame.notes.setSelectedIndex(0);
          return null;
        });
    assertEquals(
        "Compare the methods with our university reading list.",
        edt(() -> frame.notePreview.getText()));
    click(frame.editButton);
    waitFor(() -> visible(PaperEditorDialog.class) != null);
    PaperEditorDialog edit = edt(() -> visible(PaperEditorDialog.class));
    edt(
        () -> {
          edit.titleField.setText("AI in University Education");
          edit.saveButton.doClick();
          return null;
        });
    waitFor(
        () ->
            !edit.isDisplayable()
                && frame.current != null
                && frame.current.paper().metadata().title().equals("AI in University Education")
                && frame.addButton.isEnabled());
    assertEquals(1, service.statistics().total());
    Paper p = service.search(PaperFilter.all(), 1, 20).papers().get(0);
    assertEquals(ReadingStatus.READING, p.status());
    assertTrue(p.favourite());
    assertEquals(1, service.notes(p.id()).size());
    Path screenshots = Path.of("target", "gui-evidence");
    Files.createDirectories(screenshots);
    for (int width : new int[] {1280, 1366}) {
      edt(
          () -> {
            frame.setSize(width, width == 1280 ? 720 : 768);
            frame.validate();
            return null;
          });
      new Robot().waitForIdle();
      BufferedImage image =
          edt(
              () -> {
                Container content = frame.getContentPane();
                BufferedImage shot =
                    new BufferedImage(
                        content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = shot.createGraphics();
                content.printAll(g);
                g.dispose();
                return shot;
              });
      ImageIO.write(image, "png", screenshots.resolve("library-" + width + ".png").toFile());
    }
    edt(
        () -> {
          frame.keyword.setText("unmatched query");
          frame.search.doClick();
          return null;
        });
    waitFor(() -> frame.model.getRowCount() == 0);
    assertTrue(edt(() -> frame.detailText.getText().contains("No papers match")));
    edt(
        () -> {
          frame.clear.doClick();
          return null;
        });
    waitFor(() -> frame.model.getRowCount() == 1 && frame.addButton.isEnabled());
    edt(
        () -> {
          frame.table.setRowSelectionInterval(0, 0);
          return null;
        });
    waitFor(() -> frame.current != null && frame.deleteButton.isEnabled());
    click(frame.deleteButton);
    waitFor(() -> visible(JDialog.class) != null);
    edt(
        () -> {
          JDialog dialog = visible(JDialog.class);
          JOptionPane pane = findPane(dialog);
          assertNotNull(pane);
          pane.setValue(JOptionPane.NO_OPTION);
          return null;
        });
    waitFor(() -> frame.deleteButton.isEnabled());
    assertEquals(1, service.statistics().total());
  }

  private JOptionPane findPane(Container parent) {
    for (Component c : parent.getComponents()) {
      if (c instanceof JOptionPane p) return p;
      if (c instanceof Container nested) {
        JOptionPane found = findPane(nested);
        if (found != null) return found;
      }
    }
    return null;
  }
}
