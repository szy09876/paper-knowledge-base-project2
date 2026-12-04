import java.nio.file.*;
import java.sql.*;

/** Separate JVM used only to verify Derby's embedded database ownership. */
public class DatabaseLockProbe {
  public static void main(String[] args) throws Exception {
    try (Database db = new Database(Path.of(args[0]))) {
      db.initialize();
      System.exit(0);
    } catch (SQLException e) {
      System.out.println(e.getSQLState() + ": " + e.getMessage());
      System.exit(2);
    }
  }
}
