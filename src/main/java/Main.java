
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Scanner;
import java.util.Set;
import java.time.Year;
import java.util.function.Predicate;

// Main.java
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        try {
            Files.createDirectories(Paths.get("data"));
            FileBasedRepository repository = new FileBasedRepository(Paths.get("data", "papers.tsv"));
            PaperService service = new PaperService(repository);
            try (Scanner scanner = new Scanner(System.in)) {
                new CuiMainUI(service, scanner, System.out).run();
            }
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Unable to start the paper knowledge base: " + e.getMessage());
            System.exit(1);
        }
    }
}

// Paper.java
class Paper {
    private int id;
    private String title;
    private List<String> authors;
    private int year;
    private String journal;
    private String abstractText;
    private List<String> tags;

    public Paper() {
        this.authors = new ArrayList<>();
        this.tags = new ArrayList<>();
    }

    public Paper(int id, String title, List<String> authors, int year,
                 String journal, String abstractText, List<String> tags) {
        this.id = id;
        this.title = title;
        this.authors = copyList(authors);
        this.year = year;
        this.journal = journal;
        this.abstractText = abstractText;
        this.tags = copyList(tags);
    }

    private static List<String> copyList(List<String> values) {
        return values == null ? new ArrayList<>() : new ArrayList<>(values);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public List<String> getAuthors() {
        return new ArrayList<>(authors);
    }

    public void setAuthors(List<String> authors) {
        this.authors = copyList(authors);
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public String getJournal() {
        return journal;
    }

    public void setJournal(String journal) {
        this.journal = journal;
    }

    public String getAbstractText() {
        return abstractText;
    }

    public void setAbstractText(String abstractText) {
        this.abstractText = abstractText;
    }

    public List<String> getTags() {
        return new ArrayList<>(tags);
    }

    public void setTags(List<String> tags) {
        this.tags = copyList(tags);
    }

    public String toDisplayString() {
        String firstAuthor = authors.isEmpty() ? "" : authors.get(0);
        return String.format("ID: %d | %s | %s | %d | %s",
                id, title, firstAuthor, year, journal);
    }

    public String toDetailString() {
        return "ID: " + id
                + "\nTitle: " + title
                + "\nAuthors: " + String.join(", ", authors)
                + "\nYear: " + year
                + "\nJournal: " + journal
                + "\nAbstract: " + abstractText
                + "\nTags: " + String.join(", ", tags);
    }
}

// KnowledgeRepository.java
interface KnowledgeRepository {
    List<Paper> findAll() throws IOException;

    Optional<Paper> findById(int id) throws IOException;

    int allocateNextId() throws IOException;

    void save(Paper paper) throws IOException;

    boolean deleteById(int id) throws IOException;
}

// FileBasedRepository.java
class FileBasedRepository implements KnowledgeRepository {
    private static final String HEADER_PREFIX = "PAPERKB\t1\t";
    private final Path filePath;
    private List<Paper> papers;
    private int nextId;

    public FileBasedRepository(Path filePath) throws IOException {
        if (filePath == null) {
            throw new IllegalArgumentException("filePath must not be null");
        }
        this.filePath = filePath.toAbsolutePath().normalize();
        load();
    }

    private void load() throws IOException {
        if (!Files.exists(filePath)) {
            papers = new ArrayList<>();
            nextId = 1;
            writeAtomically(papers, nextId);
            return;
        }

        List<String> lines = Files.readAllLines(filePath, StandardCharsets.UTF_8);
        if (lines.isEmpty()) {
            throw invalidLine(1, "missing file header", null);
        }

        String[] header = lines.get(0).split("\t", -1);
        if (header.length != 3 || !"PAPERKB".equals(header[0]) || !"1".equals(header[1])) {
            throw invalidLine(1, "unsupported or invalid file header", null);
        }

        int loadedNextId;
        try {
            loadedNextId = Integer.parseInt(header[2]);
            if (loadedNextId < 1) {
                throw new NumberFormatException("nextId must be positive");
            }
        } catch (NumberFormatException e) {
            throw invalidLine(1, "invalid next ID", e);
        }

        List<Paper> loadedPapers = new ArrayList<>();
        Set<Integer> seenIds = new HashSet<>();
        int maxId = 0;
        for (int i = 1; i < lines.size(); i++) {
            Paper paper = decode(lines.get(i), i + 1);
            if (!seenIds.add(paper.getId())) {
                throw invalidLine(i + 1, "duplicate paper ID " + paper.getId(), null);
            }
            maxId = Math.max(maxId, paper.getId());
            loadedPapers.add(paper);
        }
        if (loadedNextId <= maxId) {
            throw invalidLine(1, "next ID must be greater than every paper ID", null);
        }

        papers = loadedPapers;
        nextId = loadedNextId;
    }

    @Override
    public synchronized List<Paper> findAll() {
        List<Paper> copies = new ArrayList<>();
        for (Paper paper : papers) {
            copies.add(copy(paper));
        }
        return copies;
    }

    @Override
    public synchronized Optional<Paper> findById(int id) {
        for (Paper paper : papers) {
            if (paper.getId() == id) {
                return Optional.of(copy(paper));
            }
        }
        return Optional.empty();
    }

    @Override
    public synchronized int allocateNextId() throws IOException {
        int allocated = nextId;
        if (allocated == Integer.MAX_VALUE) {
            throw new IOException("No paper IDs remain");
        }
        writeAtomically(papers, allocated + 1);
        nextId = allocated + 1;
        return allocated;
    }

    @Override
    public synchronized void save(Paper paper) throws IOException {
        if (paper == null || paper.getId() < 1 || paper.getId() >= nextId) {
            throw new IOException("Paper ID has not been allocated");
        }

        List<Paper> updated = new ArrayList<>();
        boolean replaced = false;
        for (Paper existing : papers) {
            if (existing.getId() == paper.getId()) {
                updated.add(copy(paper));
                replaced = true;
            } else {
                updated.add(existing);
            }
        }
        if (!replaced) {
            updated.add(copy(paper));
        }

        writeAtomically(updated, nextId);
        papers = updated;
    }

    @Override
    public synchronized boolean deleteById(int id) throws IOException {
        List<Paper> updated = new ArrayList<>();
        boolean removed = false;
        for (Paper paper : papers) {
            if (paper.getId() == id) {
                removed = true;
            } else {
                updated.add(paper);
            }
        }
        if (!removed) {
            return false;
        }

        writeAtomically(updated, nextId);
        papers = updated;
        return true;
    }

    private Paper copy(Paper paper) {
        return new Paper(paper.getId(), paper.getTitle(), paper.getAuthors(), paper.getYear(),
                paper.getJournal(), paper.getAbstractText(), paper.getTags());
    }

    private void writeAtomically(List<Paper> source, int storedNextId) throws IOException {
        Path parent = filePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = Files.createTempFile(parent, filePath.getFileName().toString(), ".tmp");
        boolean moved = false;
        try {
            List<String> lines = new ArrayList<>();
            lines.add(HEADER_PREFIX + storedNextId);
            for (Paper paper : source) {
                lines.add(encode(paper));
            }
            Files.write(temp, lines, StandardCharsets.UTF_8);
            try {
                Files.move(temp, filePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, filePath, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(temp);
            }
        }
    }

    private String encode(Paper paper) {
        return paper.getId() + "\t"
                + encodeField(paper.getTitle()) + "\t"
                + encodeList(paper.getAuthors()) + "\t"
                + paper.getYear() + "\t"
                + encodeField(paper.getJournal()) + "\t"
                + encodeField(paper.getAbstractText()) + "\t"
                + encodeList(paper.getTags());
    }

    private Paper decode(String line, int lineNumber) throws IOException {
        String[] fields = line.split("\t", -1);
        if (fields.length != 7) {
            throw invalidLine(lineNumber, "expected 7 tab-separated fields", null);
        }
        try {
            int id = Integer.parseInt(fields[0]);
            int year = Integer.parseInt(fields[3]);
            if (id < 1) {
                throw new IllegalArgumentException("paper ID must be positive");
            }
            return new Paper(id, decodeField(fields[1]), decodeList(fields[2]), year,
                    decodeField(fields[4]), decodeField(fields[5]), decodeList(fields[6]));
        } catch (RuntimeException e) {
            throw invalidLine(lineNumber, "invalid paper record", e);
        }
    }

    private String encodeField(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String decodeField(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private String encodeList(List<String> values) {
        List<String> encoded = new ArrayList<>();
        for (String value : values) {
            encoded.add(encodeField(value));
        }
        return String.join(",", encoded);
    }

    private List<String> decodeList(String value) {
        List<String> decoded = new ArrayList<>();
        if (value.isEmpty()) {
            return decoded;
        }
        for (String item : value.split(",", -1)) {
            decoded.add(decodeField(item));
        }
        return decoded;
    }

    private IOException invalidLine(int lineNumber, String message, Exception cause) {
        return new IOException("Invalid data file at line " + lineNumber + ": " + message, cause);
    }
}

// PaperService.java
class PaperService {
    private final KnowledgeRepository repository;

    public PaperService(KnowledgeRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("repository must not be null");
        }
        this.repository = repository;
    }

    public Paper addPaper(String title, List<String> authors, int year, String journal,
                          String abstractText, List<String> tags) throws IOException {
        validate(title, authors, year, journal, abstractText, tags);
        Paper paper = new Paper(repository.allocateNextId(), title.trim(), trimList(authors), year,
                journal.trim(), abstractText.trim(), trimList(tags));
        repository.save(paper);
        return copy(paper);
    }

    public List<Paper> getAllPapers() throws IOException {
        return repository.findAll();
    }

    public int getTotalCount() throws IOException {
        return repository.findAll().size();
    }

    public List<Paper> getPage(int pageNumber, int pageSize) throws IOException {
        if (pageNumber < 1) {
            throw new IllegalArgumentException("Page number must be at least 1");
        }
        if (pageSize < 1) {
            throw new IllegalArgumentException("Page size must be at least 1");
        }

        List<Paper> papers = repository.findAll();
        long offset = (long) (pageNumber - 1) * pageSize;
        if (offset >= papers.size()) {
            return new ArrayList<>();
        }

        int fromIndex = (int) offset;
        int toIndex = (int) Math.min(offset + pageSize, papers.size());
        return new ArrayList<>(papers.subList(fromIndex, toIndex));
    }

    public List<Paper> searchByKeyword(String keyword) throws IOException {
        String query = normalize(keyword);
        if (query.isEmpty()) {
            return new ArrayList<>();
        }
        return filter(paper -> normalize(paper.getTitle()).contains(query)
                || normalize(paper.getAbstractText()).contains(query));
    }

    public List<Paper> searchByAuthor(String author) throws IOException {
        String query = normalize(author);
        if (query.isEmpty()) {
            return new ArrayList<>();
        }
        return filter(paper -> paper.getAuthors().stream()
                .map(PaperService::normalize)
                .anyMatch(name -> name.contains(query)));
    }

    public List<Paper> searchByYear(int year) throws IOException {
        return filter(paper -> paper.getYear() == year);
    }

    public List<Paper> searchByYearRange(int from, int to) throws IOException {
        if (from > to) {
            throw new IllegalArgumentException("Start year must not exceed end year");
        }
        return filter(paper -> paper.getYear() >= from && paper.getYear() <= to);
    }

    public List<Paper> searchByTag(String tag) throws IOException {
        String query = normalize(tag);
        if (query.isEmpty()) {
            return new ArrayList<>();
        }
        return filter(paper -> paper.getTags().stream()
                .map(PaperService::normalize)
                .anyMatch(query::equals));
    }

    public Optional<Paper> getPaperById(int id) throws IOException {
        return repository.findById(id);
    }

    public boolean updatePaper(int id, Paper replacement) throws IOException {
        Optional<Paper> current = repository.findById(id);
        if (!current.isPresent()) {
            return false;
        }
        if (replacement == null) {
            throw new IllegalArgumentException("Replacement paper must not be null");
        }
        validate(replacement.getTitle(), replacement.getAuthors(), replacement.getYear(),
                replacement.getJournal(), replacement.getAbstractText(), replacement.getTags());

        Paper updated = new Paper(id, replacement.getTitle().trim(), trimList(replacement.getAuthors()),
                replacement.getYear(), replacement.getJournal().trim(),
                replacement.getAbstractText().trim(), trimList(replacement.getTags()));
        repository.save(updated);
        return true;
    }

    public boolean deletePaper(int id) throws IOException {
        return repository.deleteById(id);
    }

    private void validate(String title, List<String> authors, int year, String journal,
                          String abstractText, List<String> tags) {
        requireText(title, "Title");
        requireText(journal, "Journal");
        requireText(abstractText, "Abstract");
        requireList(authors, "Authors");
        requireList(tags, "Tags");
        if (year < 1900 || year > Year.now().getValue()) {
            throw new IllegalArgumentException("Year must be between 1900 and " + Year.now().getValue());
        }
    }

    private void requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " is required");
        }
    }

    private void requireList(List<String> values, String field) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException(field + " must contain at least one value");
        }
        for (String value : values) {
            requireText(value, field + " item");
        }
    }

    private List<String> trimList(List<String> values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            result.add(value.trim());
        }
        return result;
    }

    private List<Paper> filter(Predicate<Paper> matcher) throws IOException {
        List<Paper> matches = new ArrayList<>();
        for (Paper paper : repository.findAll()) {
            if (matcher.test(paper)) {
                matches.add(paper);
            }
        }
        return matches;
    }

    private Paper copy(Paper paper) {
        return new Paper(paper.getId(), paper.getTitle(), paper.getAuthors(), paper.getYear(),
                paper.getJournal(), paper.getAbstractText(), paper.getTags());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

}

// CuiMainUI.java
class CuiMainUI {
    private static final int PAGE_SIZE = 5;

    private final PaperService service;
    private final Scanner input;
    private final PrintStream output;

    public CuiMainUI(PaperService service, Scanner input, PrintStream output) {
        if (service == null || input == null || output == null) {
            throw new IllegalArgumentException("Service, input, and output are required");
        }
        this.service = service;
        this.input = input;
        this.output = output;
    }

    public void run() {
        boolean running = true;
        while (running) {
            showMenu();
            Integer choice = readInt("Select an option: ");
            if (choice == null) {
                break;
            }
            try {
                switch (choice) {
                    case 1:
                        handleAdd();
                        break;
                    case 2:
                        handleList();
                        break;
                    case 3:
                        handleSearch();
                        break;
                    case 4:
                        handleUpdate();
                        break;
                    case 5:
                        handleDelete();
                        break;
                    case 0:
                        running = false;
                        output.println("Paper knowledge base closed.");
                        break;
                    default:
                        output.println("Invalid option. Please try again.");
                }
            } catch (IOException e) {
                output.println("Storage error; operation could not be completed: " + e.getMessage());
            } catch (IllegalArgumentException e) {
                output.println("Invalid input: " + e.getMessage());
            }
        }
    }

    private void showMenu() {
        output.println();
        output.println("=== Paper Knowledge Base Management System ===");
        output.println("1. Add a paper");
        output.println("2. List all papers");
        output.println("3. Search papers");
        output.println("4. Update a paper");
        output.println("5. Delete a paper");
        output.println("0. Exit");
    }

    private String readLine(String prompt) {
        output.print(prompt);
        output.flush();
        if (!input.hasNextLine()) {
            return null;
        }
        String value = input.nextLine();
        if (":q".equalsIgnoreCase(value.trim())) {
            output.println("Operation canceled.");
            return null;
        }
        return value;
    }

    private Integer readInt(String prompt) {
        while (true) {
            String value = readLine(prompt);
            if (value == null) {
                return null;
            }
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                output.println("Please enter a valid integer.");
            }
        }
    }

    private List<String> readList(String prompt) {
        String value = readLine(prompt);
        if (value == null) {
            return null;
        }
        String[] parts = value.split(",", -1);
        List<String> result = new ArrayList<>();
        for (String part : parts) {
            result.add(part.trim());
        }
        return result;
    }

    private void handleAdd() throws IOException {
        output.println("Add a paper (enter :q to cancel)");
        String title = readLine("Title: ");
        if (title == null) return;
        List<String> authors = readList("Authors (comma-separated): ");
        if (authors == null) return;
        Integer year = readInt("Publication year: ");
        if (year == null) return;
        String journal = readLine("Journal: ");
        if (journal == null) return;
        String abstractText = readMultilineText("Abstract (multiple lines; blank line to finish; :q to cancel):\n");
        if (abstractText == null) return;
        List<String> tags = readList("Tags (comma-separated): ");
        if (tags == null) return;

        Paper paper = service.addPaper(title, authors, year, journal, abstractText, tags);
        output.println("Paper added successfully.");
        output.println(paper.toDetailString());
    }

    private void handleList() throws IOException {
        int totalCount = service.getTotalCount();
        if (totalCount == 0) {
            output.println("No matching papers found.");
            return;
        }

        int totalPages = 1 + (totalCount - 1) / PAGE_SIZE;
        int pageNumber = 1;
        while (true) {
            List<Paper> papers = service.getPage(pageNumber, PAGE_SIZE);
            output.println("Page " + pageNumber + " of " + totalPages);
            displayResults(papers);
            output.println("Available actions:"
                    + (pageNumber > 1 ? " P Previous page" : "")
                    + (pageNumber < totalPages ? " N Next page" : "")
                    + " D View details on this page; press Enter to return to the main menu");

            String action = readLine("Select an action: ");
            if (action == null || action.trim().isEmpty()) {
                return;
            }
            if ("N".equalsIgnoreCase(action.trim())) {
                if (pageNumber < totalPages) {
                    pageNumber++;
                } else {
                    output.println("No next page.");
                }
            } else if ("P".equalsIgnoreCase(action.trim())) {
                if (pageNumber > 1) {
                    pageNumber--;
                } else {
                    output.println("No previous page.");
                }
            } else if ("D".equalsIgnoreCase(action.trim())) {
                if (!showCurrentPageDetail(papers)) {
                    return;
                }
            } else {
                output.println("Invalid action. Choose one of the available actions.");
            }
        }
    }

    private boolean showCurrentPageDetail(List<Paper> papers) throws IOException {
        Integer id = readInt("Enter a paper ID from this page to view details: ");
        if (id == null) {
            return false;
        }
        boolean listedOnPage = false;
        for (Paper paper : papers) {
            if (paper.getId() == id) {
                listedOnPage = true;
                break;
            }
        }
        if (!listedOnPage) {
            output.println("Enter an ID listed on the current page.");
            return true;
        }

        Optional<Paper> paper = service.getPaperById(id);
        if (paper.isPresent()) {
            output.println(paper.get().toDetailString());
            return readLine("Press Enter to continue browsing this page: ") != null;
        } else {
            output.println("No paper found with that ID.");
            return true;
        }
    }

    private void handleSearch() throws IOException {
        output.println("--- Search papers ---");
        output.println("1. Title or abstract keyword");
        output.println("2. Author");
        output.println("3. Year");
        output.println("4. Year range");
        output.println("5. Tag");
        output.println("0. Return to the main menu");
        Integer choice = readInt("Choose a search method: ");
        if (choice == null || choice == 0) return;

        List<Paper> results;
        switch (choice) {
            case 1: {
                String keyword = readLine("Keyword: ");
                if (keyword == null) return;
                results = service.searchByKeyword(keyword);
                break;
            }
            case 2: {
                String author = readLine("Author name: ");
                if (author == null) return;
                results = service.searchByAuthor(author);
                break;
            }
            case 3: {
                Integer year = readInt("Publication year: ");
                if (year == null) return;
                results = service.searchByYear(year);
                break;
            }
            case 4: {
                Integer from = readInt("Start year: ");
                if (from == null) return;
                Integer to = readInt("End year: ");
                if (to == null) return;
                results = service.searchByYearRange(from, to);
                break;
            }
            case 5: {
                String tag = readLine("Tag: ");
                if (tag == null) return;
                results = service.searchByTag(tag);
                break;
            }
            default:
                output.println("Invalid search method.");
                return;
        }
        displayResults(results);
    }

    private void handleUpdate() throws IOException {
        Integer id = readInt("Enter the ID of the paper to update (:q to cancel): ");
        if (id == null) return;
        Optional<Paper> found = service.getPaperById(id);
        if (!found.isPresent()) {
            output.println("No paper found with that ID.");
            return;
        }
        Paper current = found.get();
        output.println("Current record:");
        output.println(current.toDetailString());
        output.println("Leave a field blank to keep its current value; enter :q to cancel the update.");

        String title = readLine("Title [" + current.getTitle() + "]: ");
        if (title == null) return;
        List<String> authors = readOptionalList("Authors [" + String.join(", ", current.getAuthors()) + "]: ", current.getAuthors());
        if (authors == null) return;
        Integer year = readOptionalYear(current.getYear());
        if (year == null) return;
        String journal = readLine("Journal [" + current.getJournal() + "]: ");
        if (journal == null) return;
        String abstractText = readMultilineText("Abstract (multiple lines; blank line keeps the current value; :q to cancel):\n");
        if (abstractText == null) return;
        List<String> tags = readOptionalList("Tags [" + String.join(", ", current.getTags()) + "]: ", current.getTags());
        if (tags == null) return;

        Paper replacement = new Paper(id, choose(title, current.getTitle()), authors, year,
                choose(journal, current.getJournal()), choose(abstractText, current.getAbstractText()), tags);
        if (service.updatePaper(id, replacement)) {
            output.println("Paper updated successfully.");
        }
    }

    private Integer readOptionalYear(int currentYear) {
        while (true) {
            String value = readLine("Publication year [" + currentYear + "]: ");
            if (value == null) return null;
            if (value.trim().isEmpty()) return currentYear;
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                output.println("Please enter a valid integer, or press Enter to keep the current value.");
            }
        }
    }

    private String readMultilineText(String prompt) {
        output.print(prompt);
        output.flush();
        List<String> lines = new ArrayList<>();
        while (input.hasNextLine()) {
            String line = input.nextLine();
            if (":q".equalsIgnoreCase(line.trim())) {
                output.println("Operation canceled.");
                return null;
            }
            if (line.isEmpty()) {
                return String.join("\n", lines);
            }
            lines.add(line);
        }
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    private List<String> readOptionalList(String prompt, List<String> current) {
        String value = readLine(prompt);
        if (value == null) return null;
        if (value.trim().isEmpty()) return new ArrayList<>(current);
        List<String> result = new ArrayList<>();
        for (String part : value.split(",", -1)) {
            result.add(part.trim());
        }
        return result;
    }

    private String choose(String value, String current) {
        return value.trim().isEmpty() ? current : value;
    }

    private void handleDelete() throws IOException {
        Integer id = readInt("Enter the ID of the paper to delete (:q to cancel): ");
        if (id == null) return;
        Optional<Paper> found = service.getPaperById(id);
        if (!found.isPresent()) {
            output.println("No paper found with that ID.");
            return;
        }
        output.println(found.get().toDetailString());
        String confirmation = readLine("Confirm deletion? Enter Y to confirm; anything else cancels: ");
        if (confirmation == null) return;
        if ("Y".equalsIgnoreCase(confirmation.trim())) {
            service.deletePaper(id);
            output.println("Paper deleted.");
        } else {
            output.println("Deletion canceled.");
        }
    }

    private void displayResults(List<Paper> results) {
        if (results.isEmpty()) {
            output.println("No matching papers found.");
            return;
        }
        output.println("Found " + results.size() + " paper(s):");
        for (Paper paper : results) {
            output.println(paper.toDisplayString());
        }
    }

}
