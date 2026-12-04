import static org.junit.Assert.*;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import org.junit.*;
import org.junit.experimental.categories.Category;

@Category(Headful.class)
public class GuiSmokeTest {
  @Test
  public void editingTitlePreservesCommaQuoteAndNewlineLabels() throws Exception {
    java.util.List<PaperDraft> saved = new java.util.ArrayList<>();
    PaperDraft original =
        new PaperDraft(
            "Original",
            java.util.List.of("Ng, Alice", "A \"Quoted\" Name", "Line\nBreak"),
            2024,
            "Journal",
            "Abstract",
            java.util.List.of("a,b", "quote\"tag"));
    SwingUtilities.invokeAndWait(
        () -> {
          dialog = new PaperEditorDialog(null, original, saved::add);
          dialog.setModal(false);
          dialog.setVisible(true);
          dialog.titleField.setText("Changed");
          dialog.startSave();
        });
    assertEquals(original.authors(), saved.get(0).authors());
    assertEquals(original.tags(), saved.get(0).tags());
  }

  PaperEditorDialog dialog;

  @After
  public void close() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          if (dialog != null) dialog.dispose();
        });
  }

  private void open(java.util.function.Consumer<PaperDraft> save) throws Exception {
    assertFalse("GUI tests require a real desktop", GraphicsEnvironment.isHeadless());
    SwingUtilities.invokeAndWait(
        () -> {
          dialog = new PaperEditorDialog(null, TestData.draft("Existing", 2024), save);
          dialog.setModal(false);
          dialog.setVisible(true);
        });
  }

  @Test
  public void invalidYearKeepsDraftForCorrection() throws Exception {
    List<PaperDraft> saved = new ArrayList<>();
    open(saved::add);
    SwingUtilities.invokeAndWait(
        () -> {
          dialog.titleField.setText("Keep draft");
          dialog.yearField.setText("oops");
          dialog.startSave();
          assertEquals(0, saved.size());
          assertEquals("Keep draft", dialog.titleField.getText());
          assertTrue(dialog.errorLabel.getText().contains("year"));
          dialog.yearField.setText("2024");
          dialog.startSave();
          assertEquals(1, saved.size());
        });
  }

  @Test
  public void cancelWithoutChangesDoesNotSave() throws Exception {
    List<PaperDraft> saved = new ArrayList<>();
    open(saved::add);
    SwingUtilities.invokeAndWait(() -> dialog.requestClose());
    assertEquals(0, saved.size());
    assertFalse(dialog.isDisplayable());
  }

  @Test
  public void refusesToDiscardDirtyDraft() throws Exception {
    open(d -> {});
    SwingUtilities.invokeAndWait(
        () -> {
          dialog.titleField.setText("Unsaved");
          dialog.discardDecision = () -> false;
          dialog.requestClose();
          assertTrue(dialog.isDisplayable());
          assertEquals("Unsaved", dialog.titleField.getText());
        });
  }

  @Test
  public void failedStorageRetainsDraftAndEnablesRetry() throws Exception {
    open(d -> dialog.saveFailed("Database unavailable"));
    SwingUtilities.invokeAndWait(
        () -> {
          dialog.titleField.setText("Retry this");
          dialog.startSave();
          assertTrue(dialog.isDisplayable());
          assertEquals("Retry this", dialog.titleField.getText());
          assertTrue(dialog.saveButton.isEnabled());
          assertTrue(dialog.errorLabel.getText().contains("Database unavailable"));
        });
  }

  @Test
  public void longStorageErrorFitsEditorWidth() throws Exception {
    open(d -> {});
    SwingUtilities.invokeAndWait(
        () -> {
          dialog.saveFailed("The database could not complete the update. ".repeat(10));
          dialog.validate();
          assertTrue(
              "Long errors must wrap inside the editor",
              dialog.errorLabel.getPreferredSize().width < dialog.getContentPane().getWidth());
        });
  }
}
