import static org.junit.Assert.*;

import java.nio.file.*;
import java.sql.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class DatabaseTest {
  @Rule public TemporaryFolder temp = new TemporaryFolder();

  @Test
  public void createsAndReopensDatabase() throws Exception {
    Path path = temp.getRoot().toPath().resolve("library");
    try (Database db = new Database(path)) {
      db.initialize();
      try (Connection c = db.connect();
          Statement s = c.createStatement();
          ResultSet r = s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
        assertTrue(r.next());
        assertEquals(1, r.getInt(1));
      }
    }
    try (Database db = new Database(path)) {
      db.initialize();
    }
  }

  @Test
  public void rejectsUnsupportedSchemaWithoutChangingIt() throws Exception {
    try (Database db = new Database(temp.getRoot().toPath().resolve("library"))) {
      db.initialize();
      try (Connection c = db.connect();
          Statement s = c.createStatement()) {
        s.executeUpdate("UPDATE SCHEMA_INFO SET VERSION=99");
      }
      assertThrows(SQLException.class, db::initialize);
      try (Connection c = db.connect();
          Statement s = c.createStatement();
          ResultSet r = s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
        assertTrue(r.next());
        assertEquals(99, r.getInt(1));
      }
    }
  }

  @Test
  public void closingOneDatabaseDoesNotCloseAnother() throws Exception {
    Database first = new Database(temp.getRoot().toPath().resolve("first"));
    try (Database second = new Database(temp.getRoot().toPath().resolve("second"))) {
      first.initialize();
      second.initialize();
      first.close();
      try (Connection c = second.connect();
          Statement s = c.createStatement();
          ResultSet r = s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
        assertTrue(r.next());
        assertEquals(1, r.getInt(1));
      }
    }
  }

  @Test
  public void refusesUnversionedExistingTables() throws Exception {
    try (Database db = new Database(temp.getRoot().toPath().resolve("old"))) {
      try (Connection c = db.connect();
          Statement s = c.createStatement()) {
        s.executeUpdate("CREATE TABLE KEEP_ME (ID INT)");
        s.executeUpdate("INSERT INTO KEEP_ME VALUES (7)");
      }
      assertThrows(SQLException.class, db::initialize);
      try (Connection c = db.connect();
          Statement s = c.createStatement();
          ResultSet r = s.executeQuery("SELECT ID FROM KEEP_ME")) {
        assertTrue(r.next());
        assertEquals(7, r.getInt(1));
      }
    }
  }

  @Test
  public void secondJvmCannotOpenLockedDatabase() throws Exception {
    Path path = temp.getRoot().toPath().resolve("locked");
    try (Database db = new Database(path)) {
      db.initialize();
      String cp =
          System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
      Process process =
          new ProcessBuilder(
                  Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                  "-cp",
                  cp,
                  "DatabaseLockProbe",
                  path.toString())
              .redirectErrorStream(true)
              .start();
      boolean exited = process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
      if (!exited) process.destroyForcibly();
      assertTrue("Lock probe must terminate", exited);
      String output =
          new String(
              process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      assertEquals(output, 2, process.exitValue());
      assertTrue(output, output.contains("XJ040") || output.contains("XSDB6"));
    }
  }
}
