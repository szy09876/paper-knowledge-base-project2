import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class PaperModelTest {
    @Test public void protectsAuthorListFromExternalMutation() {
        List<String> authors = new ArrayList<>(List.of("Alice"));
        PaperDraft draft = new PaperDraft("Title", authors, 2024, "Journal", "Abstract", List.of("Tag"));
        authors.clear();
        assertEquals(List.of("Alice"), draft.authors());
        assertThrows(UnsupportedOperationException.class, () -> draft.authors().clear());
    }
}
