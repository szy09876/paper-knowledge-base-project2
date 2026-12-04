import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import java.sql.*;
import static org.junit.Assert.*;

public class DatabaseTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    @Test public void createsAndReopensDatabase() throws Exception {
        Path path = temp.getRoot().toPath().resolve("library");
        try (Database db = new Database(path)) {
            db.initialize();
            try(Connection c=db.connect(); Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
                assertTrue(r.next()); assertEquals(1,r.getInt(1));
            }
        }
        try(Database db = new Database(path)) { db.initialize(); }
    }
    @Test public void rejectsUnsupportedSchemaWithoutChangingIt() throws Exception {
        try(Database db=new Database(temp.getRoot().toPath().resolve("library"))) {
            db.initialize();
            try(Connection c=db.connect(); Statement s=c.createStatement()) {s.executeUpdate("UPDATE SCHEMA_INFO SET VERSION=99");}
            assertThrows(SQLException.class, db::initialize);
            try(Connection c=db.connect(); Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
                assertTrue(r.next()); assertEquals(99,r.getInt(1));
            }
        }
    }
}
