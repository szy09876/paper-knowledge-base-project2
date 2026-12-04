import java.util.*;

final class TestData {
  static PaperDraft draft(String title, int year) {
    return new PaperDraft(
        title,
        List.of("Alice Chen"),
        year,
        "Research Journal",
        "A test abstract.",
        List.of("Research"));
  }
}
