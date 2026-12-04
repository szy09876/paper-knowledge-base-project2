import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.List;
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

  public static void main(String[] args) {
    Locale.setDefault(Locale.ENGLISH);
    try {
      Path logs = Path.of("logs");
      Files.createDirectories(logs);
      Logger logger = Logger.getLogger("paperkb");
      logger.setUseParentHandlers(false);
      FileHandler handler =
          new FileHandler(logs.resolve("application.log").toString(), 1000000, 3, true);
      handler.setFormatter(new SimpleFormatter());
      logger.addHandler(handler);
      Ui.configureAppearance();
      Database database = new Database(Path.of("data", "paperkb-db"));
      database.initialize();
      ExecutorService worker =
          Executors.newSingleThreadExecutor(r -> new Thread(r, "library-worker"));
      SwingUtilities.invokeLater(
          () -> {
            LibraryFrame frame = new LibraryFrame();
            LibraryController controller =
                new LibraryController(
                    new PaperService(new DerbyPaperDao(database), Clock.systemUTC()),
                    frame,
                    worker,
                    SwingUtilities::invokeLater);
            frame.attach(
                controller,
                () -> {
                  if (!controller.beginClose()) {
                    frame.showError(
                        "A library operation is in progress. Wait for it to finish before"
                            + " closing.");
                    return;
                  }
                  frame.setEnabled(false);
                  worker.execute(
                      () -> {
                        try {
                          database.close();
                          worker.shutdown();
                          SwingUtilities.invokeLater(frame::dispose);
                        } catch (SQLException e) {
                          SwingUtilities.invokeLater(
                              () -> {
                                frame.setEnabled(true);
                                controller.cancelClose();
                                frame.showError("Unable to close the database: " + e.getMessage());
                              });
                        }
                      });
                });
            frame.setVisible(true);
            controller.refresh();
          });
    } catch (Exception e) {
      Logger.getLogger("paperkb").log(Level.SEVERE, "Startup failed", e);
      SwingUtilities.invokeLater(
          () ->
              JOptionPane.showMessageDialog(
                  null,
                  "Unable to open the paper library at "
                      + Path.of("data", "paperkb-db").toAbsolutePath()
                      + ".\n"
                      + "Close any other instance using this library, and check folder"
                      + " permissions.\n"
                      + e.getMessage(),
                  "Library startup failed",
                  JOptionPane.ERROR_MESSAGE));
    }
  }
}

// Domain snapshots do not expose mutable author/tag collections.
enum ReadingStatus {
  UNREAD("Unread"),
  READING("Reading"),
  READ("Read");
  private final String label;

  ReadingStatus(String label) {
    this.label = label;
  }

  @Override
  public String toString() {
    return label;
  }
}

record PaperDraft(
    String title,
    List<String> authors,
    int year,
    String journal,
    String abstractText,
    List<String> tags) {
  PaperDraft {
    authors = authors == null ? List.of() : List.copyOf(authors);
    tags = tags == null ? List.of() : List.copyOf(tags);
  }
}

record Paper(
    int id,
    PaperDraft metadata,
    ReadingStatus status,
    boolean favourite,
    Instant createdAt,
    Instant updatedAt) {}

record ReadingNote(int id, int paperId, String text, Instant createdAt, Instant updatedAt) {
  @Override
  public String toString() {
    return text.replace('\n', ' ');
  }
}

record PaperFilter(
    String keyword,
    String author,
    Integer fromYear,
    Integer toYear,
    String tag,
    ReadingStatus status,
    boolean favouritesOnly) {
  static PaperFilter all() {
    return new PaperFilter("", "", null, null, "", null, false);
  }
}

record PaperPage(List<Paper> papers, int matchingCount, int page, int pageSize) {
  PaperPage {
    papers = List.copyOf(papers);
  }
}

record LibraryStatistics(int total, int unread, int reading, int read, int favourites) {}

record LegacyImportPreview(Path source, String sha256, List<PaperDraft> papers) {
  LegacyImportPreview {
    papers = List.copyOf(papers);
  }
}

record ImportResult(int imported, int skipped, boolean alreadyImported) {}

final class LegacyPaperReader {
  LegacyImportPreview read(Path file) throws IOException {
    byte[] bytes = Files.readAllBytes(file);
    List<String> lines = strictUtf8(bytes).lines().toList();
    try {
      if (lines.isEmpty()) throw new IllegalArgumentException();
      String[] header = lines.get(0).split("\t", -1);
      if (header.length != 3 || !header[0].equals("PAPERKB") || !header[1].equals("1"))
        throw new IllegalArgumentException();
      int next = Integer.parseInt(header[2]);
      if (next < 1) throw new IllegalArgumentException();
      Set<Integer> ids = new HashSet<>();
      List<PaperDraft> drafts = new ArrayList<>();
      for (int i = 1; i < lines.size(); i++) {
        if (lines.get(i).isBlank()) continue;
        String[] f = lines.get(i).split("\t", -1);
        if (f.length != 7) throw new IllegalArgumentException();
        int id = Integer.parseInt(f[0]);
        if (id < 1 || id >= next || !ids.add(id)) throw new IllegalArgumentException();
        drafts.add(
            new PaperDraft(
                decode(f[1]),
                decodeList(f[2]),
                Integer.parseInt(f[3]),
                decode(f[4]),
                decode(f[5]),
                decodeList(f[6])));
      }
      return new LegacyImportPreview(
          file.toAbsolutePath(),
          HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),
          drafts);
    } catch (IllegalArgumentException e) {
      throw new IOException(
          "Invalid Project 1 file: check the version, IDs, and encoded records.", e);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private String decode(String s) throws IOException {
    return strictUtf8(Base64.getDecoder().decode(s));
  }

  private List<String> decodeList(String s) throws IOException {
    List<String> labels = new ArrayList<>();
    if (!s.isEmpty()) for (String item : s.split(",", -1)) labels.add(decode(item));
    return labels;
  }

  private String strictUtf8(byte[] bytes) throws IOException {
    return StandardCharsets.UTF_8
        .newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString();
  }
}

class NotFoundException extends RuntimeException {
  NotFoundException(String message) {
    super(message);
  }
}

class ValidationException extends IllegalArgumentException {
  ValidationException(String message) {
    super(message);
  }
}

class StorageException extends RuntimeException {
  StorageException(String message, Throwable cause) {
    super(message, cause);
  }
}

// Controller requests are asynchronous; obsolete results cannot replace current state.
record LibrarySnapshot(PaperPage page, LibraryStatistics statistics) {}

record PaperDetail(Paper paper, List<ReadingNote> notes) {
  PaperDetail {
    notes = List.copyOf(notes);
  }
}

interface LibraryView {
  void showLibrary(LibrarySnapshot snapshot);

  void showDetail(PaperDetail detail);

  void clearDetail();

  void showError(String message);

  void showBusy(boolean busy);

  void showMessage(String message);
}

final class LibraryController {
  private final PaperService service;
  private final LibraryView view;
  private final Executor background, ui;
  private PaperFilter filter = PaperFilter.all();
  private int page = 1, pending = 0, writes = 0;
  private long searchVersion = 0, selectionVersion = 0;
  private Integer selected;
  private boolean closing;

  LibraryController(PaperService service, LibraryView view, Executor background, Executor ui) {
    this.service = service;
    this.view = view;
    this.background = background;
    this.ui = ui;
  }

  private <T> void submit(
      Supplier<T> action, Consumer<T> success, Consumer<String> failure, boolean write) {
    if (closing) return;
    pending++;
    if (write) writes++;
    view.showBusy(true);
    background.execute(
        () -> {
          T result = null;
          RuntimeException error = null;
          try {
            result = action.get();
          } catch (RuntimeException e) {
            error = e;
            Logger.getLogger("paperkb").log(Level.WARNING, "Library operation failed", e);
          }
          T value = result;
          RuntimeException problem = error;
          ui.execute(
              () -> {
                pending--;
                if (write) writes--;
                view.showBusy(pending > 0);
                if (problem == null) success.accept(value);
                else
                  failure.accept(
                      problem.getMessage() == null
                          ? "The operation could not be completed."
                          : problem.getMessage());
              });
        });
  }

  void search(PaperFilter f, int requestedPage) {
    try {
      service.validate(f);
      if (requestedPage < 1) throw new ValidationException("Page must be positive.");
    } catch (ValidationException e) {
      view.showError(e.getMessage());
      return;
    }
    filter = f;
    page = requestedPage;
    long version = ++searchVersion;
    selectionVersion++;
    submit(
        () -> new LibrarySnapshot(service.search(f, requestedPage, 20), service.statistics()),
        snapshot -> {
          if (version != searchVersion) return;
          page = snapshot.page().page();
          if (selected != null
              && snapshot.page().papers().stream().noneMatch(p -> p.id() == selected)) {
            selected = null;
            selectionVersion++;
            view.clearDetail();
          }
          view.showLibrary(snapshot);
          if (selected != null) select(selected);
        },
        message -> {
          if (version == searchVersion) view.showError(message);
        },
        false);
  }

  void select(Integer id) {
    selected = id;
    long version = ++selectionVersion;
    view.clearDetail();
    if (id == null) {
      view.clearDetail();
      return;
    }
    submit(
        () -> service.find(id).map(p -> new PaperDetail(p, service.notes(id))).orElse(null),
        detail -> {
          if (version != selectionVersion || !Objects.equals(selected, id)) return;
          if (detail == null) {
            selected = null;
            view.clearDetail();
          } else view.showDetail(detail);
        },
        message -> {
          if (version == selectionVersion) view.showError(message);
        },
        false);
  }

  void refresh() {
    search(filter, page);
  }

  boolean hasPendingWrite() {
    return writes > 0;
  }

  boolean beginClose() {
    if (pending > 0) return false;
    closing = true;
    return true;
  }

  void cancelClose() {
    closing = false;
  }

  private <T> void mutate(
      Supplier<T> work, Runnable success, Consumer<String> failure, String message) {
    if (writes > 0) {
      failure.accept("Please wait for the current save to finish.");
      return;
    }
    submit(
        work,
        result -> {
          success.run();
          view.showMessage(message);
          refresh();
        },
        failure,
        true);
  }

  void add(PaperDraft d, Runnable success, Consumer<String> failure) {
    mutate(() -> service.add(d), success, failure, "Paper added.");
  }

  void edit(int id, PaperDraft d, Runnable success, Consumer<String> failure) {
    mutate(() -> service.edit(id, d), success, failure, "Paper updated.");
  }

  void delete(int id) {
    mutate(
        () -> {
          if (!service.delete(id)) throw new NotFoundException("Paper no longer exists.");
          return true;
        },
        () -> {},
        view::showError,
        "Paper deleted.");
  }

  void setStatus(int id, ReadingStatus status) {
    mutate(() -> service.setStatus(id, status), () -> {}, view::showError, "Reading status saved.");
  }

  void setFavourite(int id, boolean favourite) {
    mutate(
        () -> service.setFavourite(id, favourite),
        () -> {},
        view::showError,
        "Favourite preference saved.");
  }

  void addNote(int id, String text, Runnable success, Consumer<String> failure) {
    mutate(() -> service.addNote(id, text), success, failure, "Note added.");
  }

  void editNote(int id, int noteId, String text, Runnable success, Consumer<String> failure) {
    mutate(() -> service.editNote(id, noteId, text), success, failure, "Note updated.");
  }

  void deleteNote(int id, int noteId) {
    mutate(() -> service.deleteNote(id, noteId), () -> {}, view::showError, "Note deleted.");
  }

  void previewImport(Path path, Consumer<LegacyImportPreview> success) {
    submit(() -> service.previewImport(path), success, view::showError, false);
  }

  void importPapers(LegacyImportPreview preview) {
    if (writes > 0) {
      view.showError("Please wait for the current save to finish.");
      return;
    }
    submit(
        () -> service.importPapers(preview),
        r -> {
          view.showMessage(
              r.alreadyImported()
                  ? "This file was already imported; no records changed."
                  : "Import completed: "
                      + r.imported()
                      + " added, "
                      + r.skipped()
                      + " duplicates skipped.");
          refresh();
        },
        view::showError,
        true);
  }
}

final class PaperTableModel extends AbstractTableModel {
  private List<Paper> papers = List.of();
  private final String[] columns = {
    "ID", "Title", "Authors", "Year", "Journal", "Status", "Favourite"
  };

  void setPapers(List<Paper> papers) {
    this.papers = List.copyOf(papers);
    fireTableDataChanged();
  }

  Paper paperAt(int row) {
    return papers.get(row);
  }

  @Override
  public int getRowCount() {
    return papers.size();
  }

  @Override
  public int getColumnCount() {
    return columns.length;
  }

  @Override
  public String getColumnName(int c) {
    return columns[c];
  }

  @Override
  public Class<?> getColumnClass(int c) {
    return c == 0 || c == 3 ? Integer.class : c == 6 ? Boolean.class : String.class;
  }

  @Override
  public Object getValueAt(int row, int col) {
    Paper p = papers.get(row);
    PaperDraft d = p.metadata();
    return switch (col) {
      case 0 -> p.id();
      case 1 -> d.title();
      case 2 -> String.join(", ", d.authors());
      case 3 -> d.year();
      case 4 -> d.journal();
      case 5 -> p.status().toString();
      case 6 -> p.favourite();
      default -> "";
    };
  }
}

// Swing view: presentation and input collection only; no JDBC or business rules.
final class LibraryFrame extends JFrame implements LibraryView {
  final PaperTableModel model = new PaperTableModel();
  final JTable table = new JTable(model);
  final JTextField keyword = new JTextField(20),
      author = new JTextField(13),
      tag = new JTextField(12),
      fromYear = new JTextField(5),
      toYear = new JTextField(5);
  final JComboBox<String> statusFilter =
      new JComboBox<>(new String[] {"All statuses", "Unread", "Reading", "Read"});
  final JCheckBox favouriteFilter = new JCheckBox("Favourites only");
  final JLabel summary = new JLabel("Loading library..."),
      pageLabel = new JLabel("Page 1"),
      message = new JLabel("Ready");
  final JButton previous = new JButton("Previous"),
      next = new JButton("Next"),
      search = new JButton("Search"),
      clear = new JButton("Clear Filters"),
      refreshButton = new JButton("Refresh");
  final JButton addButton = new JButton("Add Paper"),
      importButton = new JButton("Import Project 1"),
      editButton = new JButton("Edit Paper"),
      deleteButton = new JButton("Delete Paper"),
      applyStatus = new JButton("Save Status"),
      favouriteButton = new JButton("Add Favourite"),
      addNoteButton = new JButton("Add Note"),
      editNoteButton = new JButton("Edit Note"),
      deleteNoteButton = new JButton("Delete Note");
  final JComboBox<ReadingStatus> readingStatus = new JComboBox<>(ReadingStatus.values());
  final JTextArea detailText = Ui.textArea(10, 30), notePreview = Ui.textArea(6, 28);
  final DefaultListModel<ReadingNote> notesModel = new DefaultListModel<>();
  final JList<ReadingNote> notes = new JList<>(notesModel);
  final JPanel topActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)),
      detailActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)),
      noteActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
  private LibraryController controller;
  private int page = 1, maxPage = 1;
  private boolean adjusting, busy;
  PaperDetail current;

  LibraryFrame() {
    super("Paper Knowledge Base | Project 2");
    setName("libraryFrame");
    setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
    setMinimumSize(new Dimension(1000, 650));
    setSize(1260, 730);
    setLocationRelativeTo(null);
    JPanel root = new JPanel(new BorderLayout(0, 14));
    root.setBorder(new EmptyBorder(18, 20, 12, 20));
    setContentPane(root);
    JPanel north = new JPanel();
    north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
    JPanel header = new JPanel(new BorderLayout());
    JLabel title = new JLabel("Paper Knowledge Base");
    title.setFont(new Font("Segoe UI", Font.BOLD, 24));
    header.add(title, BorderLayout.WEST);
    topActions.add(importButton);
    topActions.add(refreshButton);
    topActions.add(addButton);
    header.add(topActions, BorderLayout.EAST);
    north.add(header);
    north.add(Box.createVerticalStrut(12));
    JPanel filters = new JPanel(new GridBagLayout());
    GridBagConstraints g = new GridBagConstraints();
    g.insets = new Insets(3, 0, 3, 10);
    g.fill = GridBagConstraints.HORIZONTAL;
    g.gridy = 0;
    Ui.field(filters, g, 0, "Keyword", keyword);
    Ui.field(filters, g, 1, "Author", author);
    Ui.field(filters, g, 2, "Tag", tag);
    Ui.field(filters, g, 3, "From year", fromYear);
    Ui.field(filters, g, 4, "To year", toYear);
    Ui.field(filters, g, 5, "Reading status", statusFilter);
    JPanel filterActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    filterActions.add(favouriteFilter);
    filterActions.add(search);
    filterActions.add(clear);
    g.gridx = 0;
    g.gridy = 2;
    g.gridwidth = 6;
    filters.add(filterActions, g);
    north.add(filters);
    north.add(Box.createVerticalStrut(10));
    summary.setFont(summary.getFont().deriveFont(Font.BOLD));
    north.add(summary);
    root.add(north, BorderLayout.NORTH);
    table.setName("paperTable");
    table.setRowHeight(30);
    table.setAutoCreateRowSorter(true);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    table.setFillsViewportHeight(true);
    table.getTableHeader().setReorderingAllowed(false);
    int[] widths = {45, 260, 140, 60, 140, 75, 65};
    for (int i = 0; i < widths.length; i++)
      table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
    JPanel browser = new JPanel(new BorderLayout(0, 8));
    browser.add(new JScrollPane(table), BorderLayout.CENTER);
    JPanel paging = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    paging.add(previous);
    paging.add(pageLabel);
    paging.add(next);
    browser.add(paging, BorderLayout.SOUTH);
    JPanel details = new JPanel(new BorderLayout(0, 8));
    details.setBorder(BorderFactory.createTitledBorder("Selected paper"));
    detailActions.setLayout(new GridLayout(0, 2, 6, 6));
    detailActions.add(editButton);
    detailActions.add(deleteButton);
    detailActions.add(readingStatus);
    detailActions.add(applyStatus);
    detailActions.add(favouriteButton);
    details.add(detailActions, BorderLayout.NORTH);
    JPanel notesPanel = new JPanel(new BorderLayout(0, 8));
    JSplitPane noteSplit =
        new JSplitPane(
            JSplitPane.VERTICAL_SPLIT, new JScrollPane(notes), new JScrollPane(notePreview));
    noteSplit.setResizeWeight(.45);
    notePreview.setText("Select a note to read its complete text.");
    notesPanel.add(noteSplit, BorderLayout.CENTER);
    notesPanel.add(noteActions, BorderLayout.SOUTH);
    notes.setName("notesList");
    notes.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    noteActions.add(addNoteButton);
    noteActions.add(editNoteButton);
    noteActions.add(deleteNoteButton);
    notes.setCellRenderer(
        new DefaultListCellRenderer() {
          @Override
          public Component getListCellRendererComponent(
              JList<?> list, Object value, int index, boolean selected, boolean focused) {
            JLabel label =
                (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
            if (value instanceof ReadingNote n) {
              String s = n.text().replace('\n', ' ');
              label.setText(
                  "<html>"
                      + Ui.html(s.length() > 75 ? s.substring(0, 75) + "..." : s)
                      + "<br><small>"
                      + n.updatedAt().toString()
                      + "</small></html>");
              label.setBorder(new EmptyBorder(8, 8, 8, 8));
            }
            return label;
          }
        });
    JTabbedPane tabs = new JTabbedPane();
    tabs.addTab("Details", new JScrollPane(detailText));
    tabs.addTab("Reading notes", notesPanel);
    details.add(tabs, BorderLayout.CENTER);
    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, browser, details);
    split.setResizeWeight(.64);
    split.setDividerLocation(755);
    browser.setMinimumSize(new Dimension(480, 200));
    details.setMinimumSize(new Dimension(300, 200));
    root.add(split, BorderLayout.CENTER);
    root.add(message, BorderLayout.SOUTH);
    clearDetail();
    previous.setEnabled(false);
    next.setEnabled(false);
    keyword.setName("keyword");
    author.setName("author");
    tag.setName("tag");
    fromYear.setName("fromYear");
    toYear.setName("toYear");
    search.setName("search");
    addButton.setName("addPaper");
    editButton.setName("editPaper");
    deleteButton.setName("deletePaper");
    addNoteButton.setName("addNote");
  }

  void attach(LibraryController controller, Runnable close) {
    this.controller = controller;
    refreshButton.addActionListener(e -> controller.refresh());
    search.addActionListener(e -> search());
    clear.addActionListener(
        e -> {
          keyword.setText("");
          author.setText("");
          tag.setText("");
          fromYear.setText("");
          toYear.setText("");
          statusFilter.setSelectedIndex(0);
          favouriteFilter.setSelected(false);
          search();
        });
    for (JTextField f : List.of(keyword, author, tag, fromYear, toYear))
      f.addActionListener(e -> search());
    previous.addActionListener(e -> searchPage(page - 1));
    next.addActionListener(e -> searchPage(page + 1));
    table
        .getSelectionModel()
        .addListSelectionListener(
            e -> {
              if (!e.getValueIsAdjusting() && !adjusting) {
                int row = table.getSelectedRow();
                controller.select(
                    row < 0 ? null : model.paperAt(table.convertRowIndexToModel(row)).id());
              }
            });
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent e) {
            close.run();
          }
        });
    addButton.addActionListener(e -> editPaper(null));
    editButton.addActionListener(
        e -> {
          if (current != null) editPaper(current.paper());
        });
    deleteButton.addActionListener(
        e -> {
          if (current != null) {
            Paper p = current.paper();
            if (JOptionPane.showConfirmDialog(
                    this,
                    "Delete paper #"
                        + p.id()
                        + "?\n"
                        + p.metadata().title()
                        + "\nAll of its reading notes will also be deleted.",
                    "Confirm paper deletion",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE)
                == JOptionPane.YES_OPTION) controller.delete(p.id());
          }
        });
    applyStatus.addActionListener(
        e -> {
          if (current != null)
            controller.setStatus(
                current.paper().id(), (ReadingStatus) readingStatus.getSelectedItem());
        });
    favouriteButton.addActionListener(
        e -> {
          if (current != null)
            controller.setFavourite(current.paper().id(), !current.paper().favourite());
        });
    addNoteButton.addActionListener(e -> editNote(null));
    editNoteButton.addActionListener(
        e -> {
          if (notes.getSelectedValue() != null) editNote(notes.getSelectedValue());
        });
    deleteNoteButton.addActionListener(
        e -> {
          ReadingNote n = notes.getSelectedValue();
          if (n != null
              && JOptionPane.showConfirmDialog(
                      this,
                      "Delete the selected reading note?",
                      "Confirm note deletion",
                      JOptionPane.YES_NO_OPTION)
                  == JOptionPane.YES_OPTION) controller.deleteNote(n.paperId(), n.id());
        });
    notes.addListSelectionListener(
        e -> {
          ReadingNote n = notes.getSelectedValue();
          notePreview.setText(n == null ? "Select a note to read its complete text." : n.text());
          notePreview.setCaretPosition(0);
          updateActions();
        });
    importButton.addActionListener(e -> importFile());
    getRootPane()
        .registerKeyboardAction(
            e -> {
              if (addButton.isEnabled()) addButton.doClick();
            },
            KeyStroke.getKeyStroke(
                KeyEvent.VK_N, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()),
            JComponent.WHEN_IN_FOCUSED_WINDOW);
  }

  private void editPaper(Paper paper) {
    PaperEditorDialog[] dialog = {null};
    dialog[0] =
        new PaperEditorDialog(
            this,
            paper == null ? null : paper.metadata(),
            draft -> {
              if (paper == null)
                controller.add(draft, dialog[0]::saveCompleted, dialog[0]::saveFailed);
              else
                controller.edit(paper.id(), draft, dialog[0]::saveCompleted, dialog[0]::saveFailed);
            });
    dialog[0].setVisible(true);
  }

  private void editNote(ReadingNote note) {
    if (current == null) return;
    int paperId = current.paper().id();
    NoteEditorDialog[] dialog = {null};
    dialog[0] =
        new NoteEditorDialog(
            this,
            note == null ? null : note.text(),
            value -> {
              if (note == null)
                controller.addNote(paperId, value, dialog[0]::saveCompleted, dialog[0]::saveFailed);
              else
                controller.editNote(
                    paperId, note.id(), value, dialog[0]::saveCompleted, dialog[0]::saveFailed);
            });
    dialog[0].setVisible(true);
  }

  private void importFile() {
    JFileChooser chooser = new JFileChooser();
    chooser.setDialogTitle("Select a Project 1 papers.tsv file");
    if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
    controller.previewImport(
        chooser.getSelectedFile().toPath(),
        p -> {
          if (JOptionPane.showConfirmDialog(
                  this,
                  "Import "
                      + p.papers().size()
                      + " paper(s) from "
                      + p.source().getFileName()
                      + "?\n"
                      + "New database IDs will be assigned. Existing duplicates are skipped.\n"
                      + "Your original file will not be changed.",
                  "Confirm Project 1 import",
                  JOptionPane.YES_NO_OPTION)
              == JOptionPane.YES_OPTION) controller.importPapers(p);
        });
  }

  private void search() {
    searchPage(1);
  }

  private void searchPage(int requested) {
    try {
      ReadingStatus status =
          statusFilter.getSelectedIndex() == 0
              ? null
              : ReadingStatus.values()[statusFilter.getSelectedIndex() - 1];
      controller.search(
          new PaperFilter(
              keyword.getText(),
              author.getText(),
              Ui.optionalYear(fromYear.getText()),
              Ui.optionalYear(toYear.getText()),
              tag.getText(),
              status,
              favouriteFilter.isSelected()),
          requested);
    } catch (ValidationException e) {
      showError(e.getMessage());
    }
  }

  @Override
  public void showLibrary(LibrarySnapshot s) {
    int selectedRow = table.getSelectedRow();
    Integer keep =
        selectedRow < 0 ? null : model.paperAt(table.convertRowIndexToModel(selectedRow)).id();
    adjusting = true;
    try {
      model.setPapers(s.page().papers());
      if (keep != null) {
        for (int i = 0; i < model.getRowCount(); i++)
          if (model.paperAt(i).id() == keep) {
            int v = table.convertRowIndexToView(i);
            table.setRowSelectionInterval(v, v);
            break;
          }
      }
    } finally {
      adjusting = false;
    }
    page = s.page().page();
    maxPage = Math.max(1, (s.page().matchingCount() + 19) / 20);
    pageLabel.setText(
        "Page " + page + " of " + maxPage + "  |  " + s.page().matchingCount() + " matching");
    LibraryStatistics t = s.statistics();
    summary.setText(
        "Library: "
            + t.total()
            + " papers   |   Unread "
            + t.unread()
            + "   Reading "
            + t.reading()
            + "   Read "
            + t.read()
            + "   Favourites "
            + t.favourites());
    if (s.page().papers().isEmpty()) {
      clearDetail();
      detailText.setText(
          t.total() == 0
              ? "Your library is empty.\n\n"
                  + "Add a paper or import your Project 1 file to get started."
              : "No papers match these filters.\n\nTry a different search or clear the filters.");
    }
    updateActions();
  }

  @Override
  public void showDetail(PaperDetail detail) {
    current = detail;
    Paper p = detail.paper();
    PaperDraft d = p.metadata();
    detailText.setText(
        d.title()
            + "\n\n"
            + String.join(", ", d.authors())
            + "\n"
            + d.year()
            + " | "
            + d.journal()
            + "\n\nReading status: "
            + p.status()
            + "\nFavourite: "
            + (p.favourite() ? "Yes" : "No")
            + "\nTags: "
            + String.join(", ", d.tags())
            + "\n\nAbstract\n"
            + d.abstractText()
            + "\n\nPaper ID: "
            + p.id());
    detailText.setCaretPosition(0);
    readingStatus.setSelectedItem(p.status());
    favouriteButton.setText(p.favourite() ? "Remove Favourite" : "Add Favourite");
    notesModel.clear();
    detail.notes().forEach(notesModel::addElement);
    updateActions();
  }

  @Override
  public void clearDetail() {
    current = null;
    detailText.setText("Select a paper to see its details and reading notes.");
    notesModel.clear();
    updateActions();
  }

  @Override
  public void showError(String text) {
    message.setForeground(new Color(160, 35, 35));
    message.setText(text);
    JOptionPane.showMessageDialog(this, text, "Library operation", JOptionPane.ERROR_MESSAGE);
  }

  @Override
  public void showBusy(boolean busy) {
    this.busy = busy;
    setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
    refreshButton.setEnabled(!busy);
    updateActions();
  }

  @Override
  public void showMessage(String text) {
    message.setForeground(new Color(30, 95, 55));
    message.setText(text);
  }

  void updateActions() {
    previous.setEnabled(!busy && page > 1);
    next.setEnabled(!busy && page < maxPage);
    for (JButton b : List.of(addButton, importButton)) b.setEnabled(!busy);
    for (JComponent c :
        List.of(
            editButton, deleteButton, readingStatus, applyStatus, favouriteButton, addNoteButton))
      c.setEnabled(!busy && current != null);
    for (JButton b : List.of(editNoteButton, deleteNoteButton))
      b.setEnabled(!busy && current != null && notes.getSelectedValue() != null);
  }
}

// Editors keep drafts until a successful save or an explicit discard decision.
abstract class DraftEditor extends JDialog {
  final JButton saveButton = new JButton("Save"), cancelButton = new JButton("Cancel");
  final JLabel errorLabel = new JLabel(" ");
  final JPanel form = new JPanel(new GridBagLayout());
  private String initialSnapshot = "";
  boolean saving;
  BooleanSupplier discardDecision;

  DraftEditor(Window owner, String title) {
    super(owner, title, ModalityType.DOCUMENT_MODAL);
    setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
    JPanel root = new JPanel(new BorderLayout(0, 12));
    root.setBorder(new EmptyBorder(18, 20, 18, 20));
    setContentPane(root);
    root.add(new JScrollPane(form), BorderLayout.CENTER);
    JPanel bottom = new JPanel(new BorderLayout(0, 10));
    errorLabel.setForeground(new Color(165, 35, 35));
    bottom.add(errorLabel, BorderLayout.NORTH);
    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    actions.add(cancelButton);
    actions.add(saveButton);
    bottom.add(actions, BorderLayout.SOUTH);
    root.add(bottom, BorderLayout.SOUTH);
    saveButton.setName("save");
    cancelButton.setName("cancel");
    cancelButton.addActionListener(e -> requestClose());
    saveButton.addActionListener(e -> startSave());
    getRootPane().setDefaultButton(saveButton);
    getRootPane()
        .registerKeyboardAction(
            e -> requestClose(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW);
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent e) {
            requestClose();
          }
        });
  }

  void field(int row, String name, JComponent component, boolean stretch) {
    GridBagConstraints g = new GridBagConstraints();
    g.gridx = 0;
    g.gridy = row;
    g.weightx = 0;
    g.anchor = GridBagConstraints.NORTHWEST;
    g.insets = new Insets(6, 0, 6, 12);
    JLabel label = new JLabel(name);
    label.setLabelFor(
        component instanceof JScrollPane scroll ? scroll.getViewport().getView() : component);
    form.add(label, g);
    g.gridx = 1;
    g.weightx = 1;
    g.fill = stretch ? GridBagConstraints.BOTH : GridBagConstraints.HORIZONTAL;
    g.weighty = stretch ? 1 : 0;
    form.add(component, g);
  }

  void rememberInitial() {
    initialSnapshot = snapshot();
  }

  abstract String snapshot();

  abstract void startSave();

  void requestClose() {
    if (saving) {
      errorLabel.setText("Wait for the save to finish.");
      return;
    }
    if (!initialSnapshot.equals(snapshot())) {
      boolean discard =
          discardDecision != null
              ? discardDecision.getAsBoolean()
              : JOptionPane.showConfirmDialog(
                      this,
                      "Discard your unsaved changes?",
                      "Unsaved changes",
                      JOptionPane.YES_NO_OPTION)
                  == JOptionPane.YES_OPTION;
      if (!discard) return;
    }
    dispose();
  }

  void setSaving() {
    saving = true;
    saveButton.setEnabled(false);
    cancelButton.setEnabled(false);
    Ui.setEnabledRecursively(form, false);
    errorLabel.setText("Saving...");
  }

  void saveFailed(String error) {
    saving = false;
    saveButton.setEnabled(true);
    cancelButton.setEnabled(true);
    Ui.setEnabledRecursively(form, true);
    errorLabel.setText("<html><body style='width: 440px'>" + Ui.html(error) + "</body></html>");
  }

  void saveCompleted() {
    saving = false;
    dispose();
  }
}

final class PaperEditorDialog extends DraftEditor {
  final JTextField titleField = new JTextField(35),
      yearField = new JTextField(8),
      journalField = new JTextField(35);
  final JTextArea authorsField = new JTextArea(2, 35), tagsField = new JTextArea(2, 35);
  final JTextArea abstractField = new JTextArea(8, 35);
  private final Consumer<PaperDraft> save;

  PaperEditorDialog(Window owner, PaperDraft initial, Consumer<PaperDraft> save) {
    super(owner, initial == null ? "Add Paper" : "Edit Paper");
    this.save = save;
    setName("paperEditor");
    abstractField.setLineWrap(true);
    abstractField.setWrapStyleWord(true);
    field(0, "Title *", titleField, false);
    field(1, "Authors * (CSV)", new JScrollPane(authorsField), false);
    authorsField.setToolTipText(
        "Separate authors with commas. Quote a name containing a comma, for example: \"Ng, Alice\","
            + " Bob Smith");
    field(2, "Publication year *", yearField, false);
    field(3, "Journal *", journalField, false);
    field(4, "Tags * (CSV)", new JScrollPane(tagsField), false);
    tagsField.setToolTipText(
        "Separate tags with commas. Use double quotes around a tag containing a comma.");
    field(5, "Abstract *", new JScrollPane(abstractField), true);
    titleField.setName("paperTitle");
    authorsField.setName("paperAuthors");
    yearField.setName("paperYear");
    journalField.setName("paperJournal");
    tagsField.setName("paperTags");
    abstractField.setName("paperAbstract");
    if (initial != null) {
      titleField.setText(initial.title());
      authorsField.setText(LabelCsv.format(initial.authors()));
      yearField.setText(Integer.toString(initial.year()));
      journalField.setText(initial.journal());
      tagsField.setText(LabelCsv.format(initial.tags()));
      abstractField.setText(initial.abstractText());
    }
    rememberInitial();
    setSize(740, 520);
    setMinimumSize(new Dimension(620, 420));
    setLocationRelativeTo(owner);
  }

  @Override
  String snapshot() {
    return titleField.getText()
        + "\u0000"
        + authorsField.getText()
        + "\u0000"
        + yearField.getText()
        + "\u0000"
        + journalField.getText()
        + "\u0000"
        + tagsField.getText()
        + "\u0000"
        + abstractField.getText();
  }

  @Override
  void startSave() {
    if (saving) return;
    try {
      Integer year = Ui.optionalYear(yearField.getText());
      if (year == null) throw new ValidationException("Publication year is required.");
      PaperDraft d =
          new PaperDraft(
              titleField.getText(),
              LabelCsv.parse(authorsField.getText()),
              year,
              journalField.getText(),
              abstractField.getText(),
              LabelCsv.parse(tagsField.getText()));
      setSaving();
      save.accept(d);
    } catch (RuntimeException e) {
      saveFailed(e.getMessage());
    }
  }
}

final class LabelCsv {
  private LabelCsv() {}

  static String format(List<String> labels) {
    return labels.stream()
        .map(s -> "\"" + s.replace("\"", "\"\"") + "\"")
        .collect(java.util.stream.Collectors.joining(", "));
  }

  static List<String> parse(String input) {
    List<String> result = new ArrayList<>();
    int index = 0;
    while (true) {
      while (index < input.length() && Character.isWhitespace(input.charAt(index))) index++;
      StringBuilder value = new StringBuilder();
      if (index < input.length() && input.charAt(index) == '\"') {
        index++;
        boolean closed = false;
        while (index < input.length()) {
          char ch = input.charAt(index++);
          if (ch == '\"') {
            if (index < input.length() && input.charAt(index) == '\"') {
              value.append('\"');
              index++;
            } else {
              closed = true;
              break;
            }
          } else value.append(ch);
        }
        if (!closed)
          throw new ValidationException("Close the quoted author or tag with a double quote.");
        while (index < input.length() && Character.isWhitespace(input.charAt(index))) index++;
        if (index < input.length() && input.charAt(index) != ',')
          throw new ValidationException("Separate author or tag entries with commas.");
      } else {
        while (index < input.length() && input.charAt(index) != ',') {
          char ch = input.charAt(index++);
          if (ch == '\"')
            throw new ValidationException(
                "Quote the entire author or tag if it contains a double quote.");
          value.append(ch);
        }
      }
      result.add(value.toString().trim());
      if (index == input.length()) return List.copyOf(result);
      index++;
    }
  }
}

final class NoteEditorDialog extends DraftEditor {
  final JTextArea text = new JTextArea(12, 40);
  private final Consumer<String> save;

  NoteEditorDialog(Window owner, String initial, Consumer<String> save) {
    super(owner, initial == null ? "Add Reading Note" : "Edit Reading Note");
    this.save = save;
    text.setName("noteText");
    text.setLineWrap(true);
    text.setWrapStyleWord(true);
    text.setText(initial == null ? "" : initial);
    field(0, "Reading note *", new JScrollPane(text), true);
    rememberInitial();
    setSize(650, 420);
    setLocationRelativeTo(owner);
  }

  @Override
  String snapshot() {
    return text.getText();
  }

  @Override
  void startSave() {
    if (saving) return;
    setSaving();
    try {
      save.accept(text.getText());
    } catch (RuntimeException e) {
      saveFailed(e.getMessage());
    }
  }
}

final class Ui {
  private Ui() {}

  static void configureAppearance() throws Exception {
    UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
    for (String key :
        List.of(
            "Label.font",
            "Button.font",
            "TextField.font",
            "TextArea.font",
            "Table.font",
            "ComboBox.font",
            "CheckBox.font",
            "List.font",
            "TabbedPane.font")) UIManager.put(key, new Font("Segoe UI", Font.PLAIN, 13));
    UIManager.put("control", new Color(246, 247, 250));
  }

  static JTextArea textArea(int rows, int columns) {
    JTextArea area = new JTextArea(rows, columns);
    area.setLineWrap(true);
    area.setWrapStyleWord(true);
    area.setEditable(false);
    area.setMargin(new Insets(12, 12, 12, 12));
    area.setFont(new Font("Segoe UI", Font.PLAIN, 13));
    return area;
  }

  static void field(
      JPanel panel, GridBagConstraints g, int column, String label, JComponent control) {
    g.gridwidth = 1;
    g.gridx = column;
    g.gridy = 0;
    g.weightx = column == 0 ? 2 : 1;
    JLabel l = new JLabel(label);
    l.setLabelFor(control);
    panel.add(l, g);
    g.gridy = 1;
    panel.add(control, g);
  }

  static Integer optionalYear(String s) {
    if (s.trim().isEmpty()) return null;
    try {
      return Integer.valueOf(s.trim());
    } catch (NumberFormatException e) {
      throw new ValidationException("Enter a valid publication year.");
    }
  }

  static String html(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
  }

  static void setEnabledRecursively(Container parent, boolean enabled) {
    for (Component c : parent.getComponents()) {
      c.setEnabled(enabled);
      if (c instanceof Container nested) setEnabledRecursively(nested, enabled);
    }
  }
}

// Business rules are shared by forms and import; the GUI never duplicates them.
class PaperService {
  private final PaperDao dao;
  private final Clock clock;

  PaperService(PaperDao dao, Clock clock) {
    this.dao = Objects.requireNonNull(dao);
    this.clock = Objects.requireNonNull(clock);
  }

  private String text(String value, String field, int max) {
    if (value == null || value.trim().isEmpty())
      throw new ValidationException(field + " is required.");
    String result = value.trim();
    if (result.length() > max)
      throw new ValidationException(field + " must contain at most " + max + " characters.");
    return result;
  }

  private List<String> labels(List<String> labels, String field, boolean unique) {
    if (labels == null || labels.isEmpty() || labels.size() > 50)
      throw new ValidationException(field + " must contain 1-50 entries.");
    List<String> result = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String label : labels) {
      String clean = text(label, field + " entry", 200);
      if (!unique || seen.add(DerbyPaperDao.normalize(clean))) result.add(clean);
    }
    return result;
  }

  private void year(int year) {
    if (year < 1900 || year > Year.now(clock).getValue())
      throw new ValidationException(
          "Year must be between 1900 and " + Year.now(clock).getValue() + ".");
  }

  PaperDraft validate(PaperDraft d) {
    if (d == null) throw new ValidationException("Paper information is required.");
    year(d.year());
    return new PaperDraft(
        text(d.title(), "Title", 500),
        labels(d.authors(), "Authors", false),
        d.year(),
        text(d.journal(), "Journal", 500),
        text(d.abstractText(), "Abstract", 20000),
        labels(d.tags(), "Tags", true));
  }

  PaperFilter validate(PaperFilter f) {
    if (f == null) throw new ValidationException("Search filter is required.");
    if (f.fromYear() != null) year(f.fromYear());
    if (f.toYear() != null) year(f.toYear());
    if (f.fromYear() != null && f.toYear() != null && f.fromYear() > f.toYear())
      throw new ValidationException("Start year must not exceed end year.");
    return f;
  }

  private <T> T store(SqlWorkNoConnection<T> action) {
    try {
      return action.run();
    } catch (SQLException e) {
      throw new StorageException(
          "Unable to access the library. Your operation was not reported as saved. "
              + e.getMessage(),
          e);
    }
  }

  private void id(int id) {
    if (id < 1) throw new ValidationException("Select a valid paper.");
  }

  Paper add(PaperDraft d) {
    PaperDraft valid = validate(d);
    return store(() -> dao.insert(valid));
  }

  Paper edit(int id, PaperDraft d) {
    id(id);
    PaperDraft valid = validate(d);
    return store(() -> dao.updateMetadata(id, valid));
  }

  boolean delete(int id) {
    id(id);
    return store(() -> dao.delete(id));
  }

  Optional<Paper> find(int id) {
    id(id);
    return store(() -> dao.findById(id));
  }

  PaperPage search(PaperFilter f, int page, int size) {
    validate(f);
    return store(() -> dao.search(f, page, size));
  }

  LibraryStatistics statistics() {
    return store(dao::statistics);
  }

  Paper setStatus(int id, ReadingStatus status) {
    id(id);
    if (status == null) throw new ValidationException("Choose a reading status.");
    return store(() -> dao.setStatus(id, status));
  }

  Paper setFavourite(int id, boolean favourite) {
    id(id);
    return store(() -> dao.setFavourite(id, favourite));
  }

  List<ReadingNote> notes(int id) {
    id(id);
    return store(() -> dao.notes(id));
  }

  ReadingNote addNote(int id, String value) {
    id(id);
    String clean = text(value, "Note", 10000);
    return store(() -> dao.addNote(id, clean));
  }

  ReadingNote editNote(int id, int noteId, String value) {
    id(id);
    String clean = text(value, "Note", 10000);
    return store(() -> dao.updateNote(id, noteId, clean));
  }

  boolean deleteNote(int id, int noteId) {
    id(id);
    return store(() -> dao.deleteNote(id, noteId));
  }

  LegacyImportPreview previewImport(Path file) {
    try {
      LegacyImportPreview p = new LegacyPaperReader().read(file);
      return new LegacyImportPreview(
          p.source(), p.sha256(), p.papers().stream().map(this::validate).toList());
    } catch (IOException e) {
      throw new ValidationException("Cannot import this file. " + e.getMessage());
    }
  }

  ImportResult importPapers(LegacyImportPreview p) {
    if (p == null || p.sha256() == null || !p.sha256().matches("[0-9a-f]{64}"))
      throw new ValidationException("Invalid import preview.");
    LegacyImportPreview clean =
        new LegacyImportPreview(
            p.source(), p.sha256(), p.papers().stream().map(this::validate).toList());
    return store(() -> dao.importBatch(clean));
  }
}

@FunctionalInterface
interface SqlWorkNoConnection<T> {
  T run() throws SQLException;
}

// DAO boundary: only this layer knows JDBC and the relational layout.
interface PaperDao {
  ImportResult importBatch(LegacyImportPreview preview) throws SQLException;

  Paper setStatus(int id, ReadingStatus status) throws SQLException;

  Paper setFavourite(int id, boolean favourite) throws SQLException;

  List<ReadingNote> notes(int paperId) throws SQLException;

  ReadingNote addNote(int paperId, String text) throws SQLException;

  ReadingNote updateNote(int paperId, int noteId, String text) throws SQLException;

  boolean deleteNote(int paperId, int noteId) throws SQLException;

  PaperPage search(PaperFilter filter, int page, int pageSize) throws SQLException;

  LibraryStatistics statistics() throws SQLException;

  Paper insert(PaperDraft draft) throws SQLException;

  Optional<Paper> findById(int id) throws SQLException;

  Paper updateMetadata(int id, PaperDraft draft) throws SQLException;

  boolean delete(int id) throws SQLException;
}

@FunctionalInterface
interface SqlWork<T> {
  T run(Connection c) throws SQLException;
}

final class DerbyPaperDao implements PaperDao {
  private final Database database;

  DerbyPaperDao(Database database) {
    this.database = Objects.requireNonNull(database);
  }

  private String duplicateKey(PaperDraft d) {
    List<String> pieces = new ArrayList<>();
    pieces.add(normalize(d.title()));
    pieces.add(Integer.toString(d.year()));
    pieces.add(normalize(d.journal()));
    pieces.addAll(d.authors().stream().map(DerbyPaperDao::normalize).toList());
    return pieces.stream().map(s -> s.length() + ":" + s).reduce("", String::concat);
  }

  @Override
  public ImportResult importBatch(LegacyImportPreview preview) throws SQLException {
    return transaction(
        c -> {
          try (PreparedStatement p =
              c.prepareStatement(
                  "SELECT IMPORTED_COUNT,SKIPPED_COUNT FROM IMPORT_HISTORY WHERE CONTENT_HASH=?")) {
            p.setString(1, preview.sha256());
            try (ResultSet r = p.executeQuery()) {
              if (r.next()) return new ImportResult(0, preview.papers().size(), true);
            }
          }
          Set<String> existing = new HashSet<>();
          try (Statement s = c.createStatement();
              ResultSet r = s.executeQuery("SELECT * FROM PAPERS")) {
            while (r.next()) existing.add(duplicateKey(map(c, r).metadata()));
          }
          int imported = 0, skipped = 0;
          for (PaperDraft d : preview.papers()) {
            if (!existing.add(duplicateKey(d))) {
              skipped++;
              continue;
            }
            insert(c, d);
            imported++;
          }
          update(
              c,
              "INSERT INTO IMPORT_HISTORY VALUES (?,?,?,?)",
              preview.sha256(),
              Timestamp.from(Instant.now()),
              imported,
              skipped);
          return new ImportResult(imported, skipped, false);
        });
  }

  @Override
  public Paper setStatus(int id, ReadingStatus status) throws SQLException {
    return transaction(
        c -> {
          require(c, id);
          update(
              c,
              "UPDATE PAPERS SET READING_STATUS=?,UPDATED_AT=? WHERE ID=?",
              status.name(),
              Timestamp.from(Instant.now()),
              id);
          return require(c, id);
        });
  }

  @Override
  public Paper setFavourite(int id, boolean favourite) throws SQLException {
    return transaction(
        c -> {
          require(c, id);
          update(
              c,
              "UPDATE PAPERS SET FAVOURITE=?,UPDATED_AT=? WHERE ID=?",
              favourite ? 1 : 0,
              Timestamp.from(Instant.now()),
              id);
          return require(c, id);
        });
  }

  private ReadingNote mapNote(ResultSet r) throws SQLException {
    return new ReadingNote(
        r.getInt("ID"),
        r.getInt("PAPER_ID"),
        r.getString("NOTE_TEXT"),
        r.getTimestamp("CREATED_AT").toInstant(),
        r.getTimestamp("UPDATED_AT").toInstant());
  }

  private List<ReadingNote> notes(Connection c, int paperId) throws SQLException {
    List<ReadingNote> notes = new ArrayList<>();
    try (PreparedStatement p =
        c.prepareStatement(
            "SELECT * FROM READING_NOTES WHERE PAPER_ID=? ORDER BY CREATED_AT, ID")) {
      p.setInt(1, paperId);
      try (ResultSet r = p.executeQuery()) {
        while (r.next()) notes.add(mapNote(r));
      }
    }
    return List.copyOf(notes);
  }

  @Override
  public List<ReadingNote> notes(int paperId) throws SQLException {
    return transaction(c -> notes(c, paperId));
  }

  @Override
  public ReadingNote addNote(int paperId, String text) throws SQLException {
    return transaction(
        c -> {
          require(c, paperId);
          Instant now = Instant.now();
          int id;
          try (PreparedStatement p =
              c.prepareStatement(
                  "INSERT INTO READING_NOTES (PAPER_ID,NOTE_TEXT,CREATED_AT,UPDATED_AT) VALUES"
                      + " (?,?,?,?)",
                  Statement.RETURN_GENERATED_KEYS)) {
            bind(p, paperId, text, Timestamp.from(now), Timestamp.from(now));
            p.executeUpdate();
            try (ResultSet r = p.getGeneratedKeys()) {
              r.next();
              id = r.getInt(1);
            }
          }
          return new ReadingNote(id, paperId, text, now, now);
        });
  }

  @Override
  public ReadingNote updateNote(int paperId, int noteId, String text) throws SQLException {
    return transaction(
        c -> {
          if (update(
                  c,
                  "UPDATE READING_NOTES SET NOTE_TEXT=?,UPDATED_AT=? WHERE ID=? AND PAPER_ID=?",
                  text,
                  Timestamp.from(Instant.now()),
                  noteId,
                  paperId)
              != 1) throw new NotFoundException("Note no longer exists for this paper.");
          return notes(c, paperId).stream().filter(n -> n.id() == noteId).findFirst().orElseThrow();
        });
  }

  @Override
  public boolean deleteNote(int paperId, int noteId) throws SQLException {
    return transaction(
        c -> update(c, "DELETE FROM READING_NOTES WHERE ID=? AND PAPER_ID=?", noteId, paperId) > 0);
  }

  private record Query(String where, List<Object> values) {}

  private Query query(PaperFilter f) {
    List<String> predicates = new ArrayList<>();
    List<Object> values = new ArrayList<>();
    String keyword = normalize(f.keyword()),
        author = normalize(f.author()),
        tag = normalize(f.tag());
    if (!keyword.isEmpty()) {
      predicates.add(
          "(LOWER(P.TITLE) LIKE ? ESCAPE '!' OR LOWER(P.ABSTRACT_TEXT) LIKE ? ESCAPE '!')");
      values.add(like(keyword));
      values.add(like(keyword));
    }
    if (!author.isEmpty()) {
      predicates.add(
          "EXISTS (SELECT 1 FROM PAPER_AUTHORS A WHERE A.PAPER_ID=P.ID AND LOWER(A.AUTHOR_NAME)"
              + " LIKE ? ESCAPE '!')");
      values.add(like(author));
    }
    if (!tag.isEmpty()) {
      predicates.add("EXISTS (SELECT 1 FROM PAPER_TAGS T WHERE T.PAPER_ID=P.ID AND T.TAG_KEY=?)");
      values.add(tag);
    }
    if (f.fromYear() != null) {
      predicates.add("P.PUBLICATION_YEAR>=?");
      values.add(f.fromYear());
    }
    if (f.toYear() != null) {
      predicates.add("P.PUBLICATION_YEAR<=?");
      values.add(f.toYear());
    }
    if (f.status() != null) {
      predicates.add("P.READING_STATUS=?");
      values.add(f.status().name());
    }
    if (f.favouritesOnly()) predicates.add("P.FAVOURITE=1");
    return new Query(
        predicates.isEmpty() ? "" : " WHERE " + String.join(" AND ", predicates), values);
  }

  private String like(String text) {
    return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
  }

  @Override
  public PaperPage search(PaperFilter filter, int page, int pageSize) throws SQLException {
    if (page < 1 || pageSize < 1 || pageSize > 100)
      throw new IllegalArgumentException("Page must be positive; page size must be 1-100.");
    return transaction(
        c -> {
          Query q = query(filter);
          int count;
          try (PreparedStatement p =
              c.prepareStatement("SELECT COUNT(*) FROM PAPERS P" + q.where())) {
            bind(p, q.values().toArray());
            try (ResultSet r = p.executeQuery()) {
              r.next();
              count = r.getInt(1);
            }
          }
          int effective = Math.min(page, Math.max(1, (count + pageSize - 1) / pageSize));
          List<Object> v = new ArrayList<>(q.values());
          v.add((effective - 1) * pageSize);
          v.add(pageSize);
          List<Paper> papers = new ArrayList<>();
          try (PreparedStatement p =
              c.prepareStatement(
                  "SELECT P.* FROM PAPERS P"
                      + q.where()
                      + " ORDER BY P.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")) {
            bind(p, v.toArray());
            try (ResultSet r = p.executeQuery()) {
              while (r.next()) papers.add(map(c, r));
            }
          }
          return new PaperPage(papers, count, effective, pageSize);
        });
  }

  @Override
  public LibraryStatistics statistics() throws SQLException {
    return transaction(
        c -> {
          try (Statement s = c.createStatement();
              ResultSet r =
                  s.executeQuery(
                      "SELECT COUNT(*), COALESCE(SUM(CASE WHEN READING_STATUS='UNREAD' THEN 1 ELSE"
                          + " 0 END),0), COALESCE(SUM(CASE WHEN READING_STATUS='READING' THEN 1"
                          + " ELSE 0 END),0), COALESCE(SUM(CASE WHEN READING_STATUS='READ' THEN 1"
                          + " ELSE 0 END),0),COALESCE(SUM(FAVOURITE),0) FROM PAPERS")) {
            r.next();
            return new LibraryStatistics(
                r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getInt(5));
          }
        });
  }

  private <T> T transaction(SqlWork<T> work) throws SQLException {
    try (Connection c = database.connect()) {
      c.setAutoCommit(false);
      c.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
      try {
        T result = work.run(c);
        c.commit();
        return result;
      } catch (SQLException | RuntimeException e) {
        c.rollback();
        throw e;
      }
    }
  }

  private static int update(Connection c, String sql, Object... values) throws SQLException {
    try (PreparedStatement p = c.prepareStatement(sql)) {
      bind(p, values);
      return p.executeUpdate();
    }
  }

  private static void bind(PreparedStatement p, Object... values) throws SQLException {
    for (int i = 0; i < values.length; i++) p.setObject(i + 1, values[i]);
  }

  static String normalize(String s) {
    return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
  }

  @Override
  public Paper insert(PaperDraft d) throws SQLException {
    return transaction(c -> insert(c, d));
  }

  private Paper insert(Connection c, PaperDraft d) throws SQLException {
    Instant now = Instant.now();
    int id;
    try (PreparedStatement p =
        c.prepareStatement(
            "INSERT INTO PAPERS"
                + " (TITLE,PUBLICATION_YEAR,JOURNAL,ABSTRACT_TEXT,CREATED_AT,UPDATED_AT) VALUES"
                + " (?,?,?,?,?,?)",
            Statement.RETURN_GENERATED_KEYS)) {
      bind(
          p,
          d.title(),
          d.year(),
          d.journal(),
          d.abstractText(),
          Timestamp.from(now),
          Timestamp.from(now));
      p.executeUpdate();
      try (ResultSet r = p.getGeneratedKeys()) {
        if (!r.next()) throw new SQLException("Missing generated paper ID");
        id = r.getInt(1);
      }
    }
    writeChildren(c, id, d);
    return find(c, id).orElseThrow();
  }

  private void writeChildren(Connection c, int id, PaperDraft d) throws SQLException {
    for (int i = 0; i < d.authors().size(); i++)
      update(c, "INSERT INTO PAPER_AUTHORS VALUES (?,?,?)", id, i, d.authors().get(i));
    for (String tag : d.tags())
      update(c, "INSERT INTO PAPER_TAGS VALUES (?,?,?)", id, normalize(tag), tag);
  }

  private List<String> strings(Connection c, String sql, int id) throws SQLException {
    List<String> values = new ArrayList<>();
    try (PreparedStatement p = c.prepareStatement(sql)) {
      p.setInt(1, id);
      try (ResultSet r = p.executeQuery()) {
        while (r.next()) values.add(r.getString(1));
      }
    }
    return values;
  }

  private Paper map(Connection c, ResultSet r) throws SQLException {
    int id = r.getInt("ID");
    List<String> authors =
        strings(
            c, "SELECT AUTHOR_NAME FROM PAPER_AUTHORS WHERE PAPER_ID=? ORDER BY AUTHOR_ORDER", id);
    List<String> tags =
        strings(c, "SELECT TAG_LABEL FROM PAPER_TAGS WHERE PAPER_ID=? ORDER BY TAG_KEY", id);
    return new Paper(
        id,
        new PaperDraft(
            r.getString("TITLE"),
            authors,
            r.getInt("PUBLICATION_YEAR"),
            r.getString("JOURNAL"),
            r.getString("ABSTRACT_TEXT"),
            tags),
        ReadingStatus.valueOf(r.getString("READING_STATUS")),
        r.getInt("FAVOURITE") == 1,
        r.getTimestamp("CREATED_AT").toInstant(),
        r.getTimestamp("UPDATED_AT").toInstant());
  }

  private Optional<Paper> find(Connection c, int id) throws SQLException {
    try (PreparedStatement p = c.prepareStatement("SELECT * FROM PAPERS WHERE ID=?")) {
      p.setInt(1, id);
      try (ResultSet r = p.executeQuery()) {
        return r.next() ? Optional.of(map(c, r)) : Optional.empty();
      }
    }
  }

  private Paper require(Connection c, int id) throws SQLException {
    return find(c, id).orElseThrow(() -> new NotFoundException("Paper no longer exists."));
  }

  @Override
  public Optional<Paper> findById(int id) throws SQLException {
    return transaction(c -> find(c, id));
  }

  @Override
  public Paper updateMetadata(int id, PaperDraft d) throws SQLException {
    return transaction(
        c -> {
          require(c, id);
          update(
              c,
              "UPDATE PAPERS SET TITLE=?,PUBLICATION_YEAR=?,JOURNAL=?,ABSTRACT_TEXT=?,UPDATED_AT=?"
                  + " WHERE ID=?",
              d.title(),
              d.year(),
              d.journal(),
              d.abstractText(),
              Timestamp.from(Instant.now()),
              id);
          update(c, "DELETE FROM PAPER_AUTHORS WHERE PAPER_ID=?", id);
          update(c, "DELETE FROM PAPER_TAGS WHERE PAPER_ID=?", id);
          writeChildren(c, id, d);
          return require(c, id);
        });
  }

  @Override
  public boolean delete(int id) throws SQLException {
    return transaction(
        c -> {
          for (String table : List.of("READING_NOTES", "PAPER_TAGS", "PAPER_AUTHORS"))
            update(c, "DELETE FROM " + table + " WHERE PAPER_ID=?", id);
          return update(c, "DELETE FROM PAPERS WHERE ID=?", id) > 0;
        });
  }
}

// Database lifecycle: connections are scoped to operations, never global singletons.
final class Database implements AutoCloseable {
  private final String url;

  Database(Path directory) throws IOException {
    Path absolute = directory.toAbsolutePath().normalize();
    Files.createDirectories(absolute.getParent());
    url = "jdbc:derby:" + absolute;
  }

  Connection connect() throws SQLException {
    return DriverManager.getConnection(url + ";create=true");
  }

  synchronized void initialize() throws SQLException {
    try (Connection c = connect()) {
      c.setAutoCommit(false);
      try {
        boolean versioned;
        try (ResultSet r =
            c.getMetaData().getTables(null, "APP", "SCHEMA_INFO", new String[] {"TABLE"})) {
          versioned = r.next();
        }
        if (versioned) {
          try (Statement s = c.createStatement();
              ResultSet r = s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
            if (!r.next() || r.getInt(1) != 1 || r.next())
              throw new SQLException(
                  "Unsupported database schema version. Your database was not changed.");
          }
        } else {
          try (ResultSet r = c.getMetaData().getTables(null, "APP", null, new String[] {"TABLE"})) {
            if (r.next())
              throw new SQLException(
                  "Existing database has no valid schema version. Your database was not changed.");
          }
          String[] ddl = {
            "CREATE TABLE SCHEMA_INFO (VERSION INT NOT NULL)",
            "INSERT INTO SCHEMA_INFO VALUES (1)",
            "CREATE TABLE PAPERS (ID INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, TITLE"
                + " VARCHAR(500) NOT NULL, PUBLICATION_YEAR INT NOT NULL, JOURNAL VARCHAR(500) NOT"
                + " NULL, ABSTRACT_TEXT CLOB NOT NULL, READING_STATUS VARCHAR(12) DEFAULT 'UNREAD'"
                + " NOT NULL CHECK (READING_STATUS IN ('UNREAD','READING','READ')), FAVOURITE"
                + " SMALLINT DEFAULT 0 NOT NULL CHECK (FAVOURITE IN (0,1)), CREATED_AT TIMESTAMP"
                + " NOT NULL, UPDATED_AT TIMESTAMP NOT NULL)",
            "CREATE TABLE PAPER_AUTHORS (PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), AUTHOR_ORDER"
                + " INT NOT NULL, AUTHOR_NAME VARCHAR(200) NOT NULL, PRIMARY"
                + " KEY(PAPER_ID,AUTHOR_ORDER))",
            "CREATE TABLE PAPER_TAGS (PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), TAG_KEY"
                + " VARCHAR(600) NOT NULL, TAG_LABEL VARCHAR(200) NOT NULL, PRIMARY"
                + " KEY(PAPER_ID,TAG_KEY))",
            "CREATE TABLE READING_NOTES (ID INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, PAPER_ID"
                + " INT NOT NULL REFERENCES PAPERS(ID), NOTE_TEXT CLOB NOT NULL, CREATED_AT"
                + " TIMESTAMP NOT NULL, UPDATED_AT TIMESTAMP NOT NULL)",
            "CREATE TABLE IMPORT_HISTORY (CONTENT_HASH CHAR(64) PRIMARY KEY, IMPORTED_AT TIMESTAMP"
                + " NOT NULL, IMPORTED_COUNT INT NOT NULL, SKIPPED_COUNT INT NOT NULL)"
          };
          try (Statement s = c.createStatement()) {
            for (String sql : ddl) s.executeUpdate(sql);
          }
        }
        c.commit();
      } catch (SQLException | RuntimeException e) {
        c.rollback();
        throw e;
      }
    }
  }

  @Override
  public void close() throws SQLException {
    try {
      DriverManager.getConnection(url + ";shutdown=true").close();
    } catch (SQLException e) {
      if (!"08006".equals(e.getSQLState()) && !"XJ004".equals(e.getSQLState())) throw e;
    }
  }
}
