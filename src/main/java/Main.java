import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.*;
import java.util.List;
import java.util.*;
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
    public static void main(String[] args) throws Exception {
        try (Database db = new Database(Path.of("data", "paperkb-db"))) {
            db.initialize();
            System.out.println("Embedded database initialized.");
        }
    }
}

// Domain snapshots do not expose mutable author/tag collections.
enum ReadingStatus {
    UNREAD("Unread"), READING("Reading"), READ("Read");
    private final String label;
    ReadingStatus(String label) { this.label=label; }
    @Override public String toString() { return label; }
}
record PaperDraft(String title, List<String> authors, int year, String journal,
                  String abstractText, List<String> tags) {
    PaperDraft { authors = authors == null ? List.of() : List.copyOf(authors);
                 tags = tags == null ? List.of() : List.copyOf(tags); }
}
record Paper(int id, PaperDraft metadata, ReadingStatus status, boolean favourite,
             Instant createdAt, Instant updatedAt) {}
record ReadingNote(int id, int paperId, String text, Instant createdAt, Instant updatedAt) {
    @Override public String toString() { return text.replace('\n',' '); }
}
record PaperFilter(String keyword, String author, Integer fromYear, Integer toYear,
                   String tag, ReadingStatus status, boolean favouritesOnly) {
    static PaperFilter all() { return new PaperFilter("","",null,null,"",null,false); }
}
record PaperPage(List<Paper> papers, int matchingCount, int page, int pageSize) {
    PaperPage { papers=List.copyOf(papers); }
}
record LibraryStatistics(int total, int unread, int reading, int read, int favourites) {}
record LegacyImportPreview(Path source,String sha256,List<PaperDraft> papers) {
    LegacyImportPreview { papers=List.copyOf(papers); }
}
record ImportResult(int imported,int skipped,boolean alreadyImported) {}
final class LegacyPaperReader {
    LegacyImportPreview read(Path file)throws IOException {
        byte[] bytes=Files.readAllBytes(file);
        List<String> lines=new String(bytes,StandardCharsets.UTF_8).lines().toList();
        try {
            if(lines.isEmpty())throw new IllegalArgumentException();String[] header=lines.get(0).split("\t",-1);
            if(header.length!=3||!header[0].equals("PAPERKB")||!header[1].equals("1"))throw new IllegalArgumentException();
            int next=Integer.parseInt(header[2]);if(next<1)throw new IllegalArgumentException();
            Set<Integer> ids=new HashSet<>();List<PaperDraft> drafts=new ArrayList<>();
            for(int i=1;i<lines.size();i++) {
                if(lines.get(i).isBlank())continue;
                String[] f=lines.get(i).split("\t",-1);if(f.length!=7)throw new IllegalArgumentException();
                int id=Integer.parseInt(f[0]);if(id<1||id>=next||!ids.add(id))throw new IllegalArgumentException();
                drafts.add(new PaperDraft(decode(f[1]),decodeList(f[2]),Integer.parseInt(f[3]),decode(f[4]),decode(f[5]),decodeList(f[6])));
            }
            return new LegacyImportPreview(file.toAbsolutePath(),HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),drafts);
        } catch(IllegalArgumentException e) {throw new IOException("Invalid Project 1 file: check the version, IDs, and encoded records.",e);}
          catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
    private List<String> decodeList(String s){return s.isEmpty()?List.of():Arrays.stream(s.split(",",-1)).map(this::decode).toList();}
}
class NotFoundException extends RuntimeException {
    NotFoundException(String message) { super(message); }
}
class ValidationException extends IllegalArgumentException {
    ValidationException(String message) { super(message); }
}
class StorageException extends RuntimeException {
    StorageException(String message, Throwable cause) { super(message,cause); }
}

// Business rules are shared by forms and import; the GUI never duplicates them.
class PaperService {
    private final PaperDao dao;
    private final Clock clock;
    PaperService(PaperDao dao,Clock clock) {this.dao=Objects.requireNonNull(dao);this.clock=Objects.requireNonNull(clock);}
    private String text(String value,String field,int max) {
        if(value==null||value.trim().isEmpty())throw new ValidationException(field+" is required.");
        String result=value.trim();if(result.length()>max)throw new ValidationException(field+" must contain at most "+max+" characters.");return result;
    }
    private List<String> labels(List<String> labels,String field,boolean unique) {
        if(labels==null||labels.isEmpty()||labels.size()>50)throw new ValidationException(field+" must contain 1-50 entries.");
        List<String> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(String label:labels){String clean=text(label,field+" entry",200);if(!unique||seen.add(DerbyPaperDao.normalize(clean)))result.add(clean);}return result;
    }
    private void year(int year){if(year<1900||year>Year.now(clock).getValue())throw new ValidationException("Year must be between 1900 and "+Year.now(clock).getValue()+".");}
    PaperDraft validate(PaperDraft d) {
        if(d==null)throw new ValidationException("Paper information is required.");year(d.year());
        return new PaperDraft(text(d.title(),"Title",500),labels(d.authors(),"Authors",false),d.year(),text(d.journal(),"Journal",500),text(d.abstractText(),"Abstract",20000),labels(d.tags(),"Tags",true));
    }
    PaperFilter validate(PaperFilter f) {
        if(f==null)throw new ValidationException("Search filter is required.");
        if(f.fromYear()!=null)year(f.fromYear());if(f.toYear()!=null)year(f.toYear());
        if(f.fromYear()!=null&&f.toYear()!=null&&f.fromYear()>f.toYear())throw new ValidationException("Start year must not exceed end year.");
        return f;
    }
    private <T> T store(SqlWorkNoConnection<T> action) {
        try{return action.run();}catch(SQLException e){throw new StorageException("Unable to access the library. Your operation was not reported as saved. "+e.getMessage(),e);}
    }
    private void id(int id){if(id<1)throw new ValidationException("Select a valid paper.");}
    Paper add(PaperDraft d){PaperDraft valid=validate(d);return store(()->dao.insert(valid));}
    Paper edit(int id,PaperDraft d){id(id);PaperDraft valid=validate(d);return store(()->dao.updateMetadata(id,valid));}
    boolean delete(int id){id(id);return store(()->dao.delete(id));}
    Optional<Paper> find(int id){id(id);return store(()->dao.findById(id));}
    PaperPage search(PaperFilter f,int page,int size){validate(f);return store(()->dao.search(f,page,size));}
    LibraryStatistics statistics(){return store(dao::statistics);}
    Paper setStatus(int id,ReadingStatus status){id(id);if(status==null)throw new ValidationException("Choose a reading status.");return store(()->dao.setStatus(id,status));}
    Paper setFavourite(int id,boolean favourite){id(id);return store(()->dao.setFavourite(id,favourite));}
    List<ReadingNote> notes(int id){id(id);return store(()->dao.notes(id));}
    ReadingNote addNote(int id,String value){id(id);String clean=text(value,"Note",10000);return store(()->dao.addNote(id,clean));}
    ReadingNote editNote(int id,int noteId,String value){id(id);String clean=text(value,"Note",10000);return store(()->dao.updateNote(id,noteId,clean));}
    boolean deleteNote(int id,int noteId){id(id);return store(()->dao.deleteNote(id,noteId));}
    LegacyImportPreview previewImport(Path file) {
        try {LegacyImportPreview p=new LegacyPaperReader().read(file);return new LegacyImportPreview(p.source(),p.sha256(),p.papers().stream().map(this::validate).toList());}
        catch(IOException e){throw new ValidationException("Cannot import this file. "+e.getMessage());}
    }
    ImportResult importPapers(LegacyImportPreview p){if(p==null||p.sha256()==null||!p.sha256().matches("[0-9a-f]{64}"))throw new ValidationException("Invalid import preview.");LegacyImportPreview clean=new LegacyImportPreview(p.source(),p.sha256(),p.papers().stream().map(this::validate).toList());return store(()->dao.importBatch(clean));}
}
@FunctionalInterface interface SqlWorkNoConnection<T>{T run()throws SQLException;}

// DAO boundary: only this layer knows JDBC and the relational layout.
interface PaperDao {
    ImportResult importBatch(LegacyImportPreview preview)throws SQLException;
    Paper setStatus(int id,ReadingStatus status) throws SQLException;
    Paper setFavourite(int id,boolean favourite) throws SQLException;
    List<ReadingNote> notes(int paperId) throws SQLException;
    ReadingNote addNote(int paperId,String text) throws SQLException;
    ReadingNote updateNote(int paperId,int noteId,String text) throws SQLException;
    boolean deleteNote(int paperId,int noteId) throws SQLException;
    PaperPage search(PaperFilter filter,int page,int pageSize) throws SQLException;
    LibraryStatistics statistics() throws SQLException;
    Paper insert(PaperDraft draft) throws SQLException;
    Optional<Paper> findById(int id) throws SQLException;
    Paper updateMetadata(int id, PaperDraft draft) throws SQLException;
    boolean delete(int id) throws SQLException;
}
@FunctionalInterface interface SqlWork<T> { T run(Connection c) throws SQLException; }
final class DerbyPaperDao implements PaperDao {
    private final Database database;
    DerbyPaperDao(Database database) { this.database=Objects.requireNonNull(database); }
    private String duplicateKey(PaperDraft d) {
        List<String> pieces=new ArrayList<>();pieces.add(normalize(d.title()));pieces.add(Integer.toString(d.year()));pieces.add(normalize(d.journal()));pieces.addAll(d.authors().stream().map(DerbyPaperDao::normalize).toList());
        return pieces.stream().map(s->s.length()+":"+s).reduce("",String::concat);
    }
    @Override public ImportResult importBatch(LegacyImportPreview preview)throws SQLException {
        return transaction(c->{
            try(PreparedStatement p=c.prepareStatement("SELECT IMPORTED_COUNT,SKIPPED_COUNT FROM IMPORT_HISTORY WHERE CONTENT_HASH=?")){p.setString(1,preview.sha256());try(ResultSet r=p.executeQuery()){if(r.next())return new ImportResult(0,preview.papers().size(),true);}}
            Set<String> existing=new HashSet<>();try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT * FROM PAPERS")){while(r.next())existing.add(duplicateKey(map(c,r).metadata()));}
            int imported=0,skipped=0;for(PaperDraft d:preview.papers()){if(!existing.add(duplicateKey(d))){skipped++;continue;}insert(c,d);imported++;}
            update(c,"INSERT INTO IMPORT_HISTORY VALUES (?,?,?,?)",preview.sha256(),Timestamp.from(Instant.now()),imported,skipped);
            return new ImportResult(imported,skipped,false);
        });
    }
    @Override public Paper setStatus(int id,ReadingStatus status)throws SQLException {return transaction(c->{require(c,id);update(c,"UPDATE PAPERS SET READING_STATUS=?,UPDATED_AT=? WHERE ID=?",status.name(),Timestamp.from(Instant.now()),id);return require(c,id);});}
    @Override public Paper setFavourite(int id,boolean favourite)throws SQLException {return transaction(c->{require(c,id);update(c,"UPDATE PAPERS SET FAVOURITE=?,UPDATED_AT=? WHERE ID=?",favourite?1:0,Timestamp.from(Instant.now()),id);return require(c,id);});}
    private ReadingNote mapNote(ResultSet r)throws SQLException {return new ReadingNote(r.getInt("ID"),r.getInt("PAPER_ID"),r.getString("NOTE_TEXT"),r.getTimestamp("CREATED_AT").toInstant(),r.getTimestamp("UPDATED_AT").toInstant());}
    private List<ReadingNote> notes(Connection c,int paperId)throws SQLException {
        List<ReadingNote> notes=new ArrayList<>();try(PreparedStatement p=c.prepareStatement("SELECT * FROM READING_NOTES WHERE PAPER_ID=? ORDER BY CREATED_AT, ID")){p.setInt(1,paperId);try(ResultSet r=p.executeQuery()){while(r.next())notes.add(mapNote(r));}}return List.copyOf(notes);
    }
    @Override public List<ReadingNote> notes(int paperId)throws SQLException {return transaction(c->notes(c,paperId));}
    @Override public ReadingNote addNote(int paperId,String text)throws SQLException {
        return transaction(c->{require(c,paperId);Instant now=Instant.now();int id;
            try(PreparedStatement p=c.prepareStatement("INSERT INTO READING_NOTES (PAPER_ID,NOTE_TEXT,CREATED_AT,UPDATED_AT) VALUES (?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){bind(p,paperId,text,Timestamp.from(now),Timestamp.from(now));p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();id=r.getInt(1);}}
            return new ReadingNote(id,paperId,text,now,now);
        });
    }
    @Override public ReadingNote updateNote(int paperId,int noteId,String text)throws SQLException {
        return transaction(c->{if(update(c,"UPDATE READING_NOTES SET NOTE_TEXT=?,UPDATED_AT=? WHERE ID=? AND PAPER_ID=?",text,Timestamp.from(Instant.now()),noteId,paperId)!=1)throw new NotFoundException("Note no longer exists for this paper.");return notes(c,paperId).stream().filter(n->n.id()==noteId).findFirst().orElseThrow();});
    }
    @Override public boolean deleteNote(int paperId,int noteId)throws SQLException {return transaction(c->update(c,"DELETE FROM READING_NOTES WHERE ID=? AND PAPER_ID=?",noteId,paperId)>0);}
    private record Query(String where,List<Object> values) {}
    private Query query(PaperFilter f) {
        List<String> predicates=new ArrayList<>(); List<Object> values=new ArrayList<>();
        String keyword=normalize(f.keyword()),author=normalize(f.author()),tag=normalize(f.tag());
        if(!keyword.isEmpty()) {predicates.add("(LOWER(P.TITLE) LIKE ? ESCAPE '!' OR LOWER(P.ABSTRACT_TEXT) LIKE ? ESCAPE '!')"); values.add(like(keyword));values.add(like(keyword));}
        if(!author.isEmpty()) {predicates.add("EXISTS (SELECT 1 FROM PAPER_AUTHORS A WHERE A.PAPER_ID=P.ID AND LOWER(A.AUTHOR_NAME) LIKE ? ESCAPE '!')");values.add(like(author));}
        if(!tag.isEmpty()) {predicates.add("EXISTS (SELECT 1 FROM PAPER_TAGS T WHERE T.PAPER_ID=P.ID AND T.TAG_KEY=?)");values.add(tag);}
        if(f.fromYear()!=null){predicates.add("P.PUBLICATION_YEAR>=?");values.add(f.fromYear());}
        if(f.toYear()!=null){predicates.add("P.PUBLICATION_YEAR<=?");values.add(f.toYear());}
        if(f.status()!=null){predicates.add("P.READING_STATUS=?");values.add(f.status().name());}
        if(f.favouritesOnly())predicates.add("P.FAVOURITE=1");
        return new Query(predicates.isEmpty()?"":" WHERE "+String.join(" AND ",predicates),values);
    }
    private String like(String text) {return "%"+text.replace("!","!!").replace("%","!%").replace("_","!_")+"%";}
    @Override public PaperPage search(PaperFilter filter,int page,int pageSize) throws SQLException {
        if(page<1||pageSize<1||pageSize>100)throw new IllegalArgumentException("Page must be positive; page size must be 1-100.");
        return transaction(c->{Query q=query(filter);int count;
            try(PreparedStatement p=c.prepareStatement("SELECT COUNT(*) FROM PAPERS P"+q.where())){bind(p,q.values().toArray());try(ResultSet r=p.executeQuery()){r.next();count=r.getInt(1);}}
            int effective=Math.min(page,Math.max(1,(count+pageSize-1)/pageSize));
            List<Object> v=new ArrayList<>(q.values());v.add((effective-1)*pageSize);v.add(pageSize);
            List<Paper> papers=new ArrayList<>();
            try(PreparedStatement p=c.prepareStatement("SELECT P.* FROM PAPERS P"+q.where()+" ORDER BY P.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")){bind(p,v.toArray());try(ResultSet r=p.executeQuery()){while(r.next())papers.add(map(c,r));}}
            return new PaperPage(papers,count,effective,pageSize);
        });
    }
    @Override public LibraryStatistics statistics() throws SQLException {
        return transaction(c->{try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT COUNT(*), COALESCE(SUM(CASE WHEN READING_STATUS='UNREAD' THEN 1 ELSE 0 END),0), COALESCE(SUM(CASE WHEN READING_STATUS='READING' THEN 1 ELSE 0 END),0), COALESCE(SUM(CASE WHEN READING_STATUS='READ' THEN 1 ELSE 0 END),0),COALESCE(SUM(FAVOURITE),0) FROM PAPERS")) {r.next();return new LibraryStatistics(r.getInt(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getInt(5));}});
    }
    private <T> T transaction(SqlWork<T> work) throws SQLException {
        try(Connection c=database.connect()) {
            c.setAutoCommit(false);
            c.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            try { T result=work.run(c); c.commit(); return result; }
            catch(SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }
    private static int update(Connection c,String sql,Object... values) throws SQLException {
        try(PreparedStatement p=c.prepareStatement(sql)) {bind(p,values);return p.executeUpdate();}
    }
    private static void bind(PreparedStatement p,Object... values) throws SQLException {
        for(int i=0;i<values.length;i++) p.setObject(i+1,values[i]);
    }
    static String normalize(String s) { return s==null?"":s.trim().toLowerCase(Locale.ROOT); }
    @Override public Paper insert(PaperDraft d) throws SQLException {return transaction(c->insert(c,d));}
    private Paper insert(Connection c,PaperDraft d) throws SQLException {
        Instant now=Instant.now(); int id;
        try(PreparedStatement p=c.prepareStatement("INSERT INTO PAPERS (TITLE,PUBLICATION_YEAR,JOURNAL,ABSTRACT_TEXT,CREATED_AT,UPDATED_AT) VALUES (?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)) {
            bind(p,d.title(),d.year(),d.journal(),d.abstractText(),Timestamp.from(now),Timestamp.from(now));p.executeUpdate();
            try(ResultSet r=p.getGeneratedKeys()) { if(!r.next())throw new SQLException("Missing generated paper ID");id=r.getInt(1); }
        }
        writeChildren(c,id,d);
        return find(c,id).orElseThrow();
    }
    private void writeChildren(Connection c,int id,PaperDraft d) throws SQLException {
        for(int i=0;i<d.authors().size();i++) update(c,"INSERT INTO PAPER_AUTHORS VALUES (?,?,?)",id,i,d.authors().get(i));
        for(String tag:d.tags()) update(c,"INSERT INTO PAPER_TAGS VALUES (?,?,?)",id,normalize(tag),tag);
    }
    private List<String> strings(Connection c,String sql,int id) throws SQLException {
        List<String> values=new ArrayList<>();
        try(PreparedStatement p=c.prepareStatement(sql)){p.setInt(1,id);try(ResultSet r=p.executeQuery()){while(r.next())values.add(r.getString(1));}}
        return values;
    }
    private Paper map(Connection c,ResultSet r) throws SQLException {
        int id=r.getInt("ID");
        List<String> authors=strings(c,"SELECT AUTHOR_NAME FROM PAPER_AUTHORS WHERE PAPER_ID=? ORDER BY AUTHOR_ORDER",id);
        List<String> tags=strings(c,"SELECT TAG_LABEL FROM PAPER_TAGS WHERE PAPER_ID=? ORDER BY TAG_KEY",id);
        return new Paper(id,new PaperDraft(r.getString("TITLE"),authors,r.getInt("PUBLICATION_YEAR"),r.getString("JOURNAL"),r.getString("ABSTRACT_TEXT"),tags),ReadingStatus.valueOf(r.getString("READING_STATUS")),r.getInt("FAVOURITE")==1,r.getTimestamp("CREATED_AT").toInstant(),r.getTimestamp("UPDATED_AT").toInstant());
    }
    private Optional<Paper> find(Connection c,int id) throws SQLException {
        try(PreparedStatement p=c.prepareStatement("SELECT * FROM PAPERS WHERE ID=?")){p.setInt(1,id);try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(map(c,r)):Optional.empty();}}
    }
    private Paper require(Connection c,int id) throws SQLException {return find(c,id).orElseThrow(()->new NotFoundException("Paper no longer exists."));}
    @Override public Optional<Paper> findById(int id) throws SQLException {return transaction(c->find(c,id));}
    @Override public Paper updateMetadata(int id,PaperDraft d) throws SQLException {
        return transaction(c->{require(c,id);update(c,"UPDATE PAPERS SET TITLE=?,PUBLICATION_YEAR=?,JOURNAL=?,ABSTRACT_TEXT=?,UPDATED_AT=? WHERE ID=?",d.title(),d.year(),d.journal(),d.abstractText(),Timestamp.from(Instant.now()),id);
            update(c,"DELETE FROM PAPER_AUTHORS WHERE PAPER_ID=?",id);update(c,"DELETE FROM PAPER_TAGS WHERE PAPER_ID=?",id);writeChildren(c,id,d);return require(c,id);});
    }
    @Override public boolean delete(int id) throws SQLException {
        return transaction(c->{for(String table:List.of("READING_NOTES","PAPER_TAGS","PAPER_AUTHORS"))update(c,"DELETE FROM "+table+" WHERE PAPER_ID=?",id);return update(c,"DELETE FROM PAPERS WHERE ID=?",id)>0;});
    }
}

// Database lifecycle: connections are scoped to operations, never global singletons.
final class Database implements AutoCloseable {
    private final String url;
    Database(Path directory) throws IOException {
        Path absolute=directory.toAbsolutePath().normalize();
        Files.createDirectories(absolute.getParent());
        url="jdbc:derby:"+absolute;
    }
    Connection connect() throws SQLException { return DriverManager.getConnection(url+";create=true"); }
    synchronized void initialize() throws SQLException {
        try(Connection c=connect()) {
            c.setAutoCommit(false);
            try {
                boolean versioned;
                try(ResultSet r=c.getMetaData().getTables(null,"APP","SCHEMA_INFO",new String[]{"TABLE"})) {versioned=r.next();}
                if(versioned) {
                    try(Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT VERSION FROM SCHEMA_INFO")) {
                        if(!r.next() || r.getInt(1)!=1 || r.next()) throw new SQLException("Unsupported database schema version. Your database was not changed.");
                    }
                } else {
                    try(ResultSet r=c.getMetaData().getTables(null,"APP",null,new String[]{"TABLE"})) {
                        if(r.next()) throw new SQLException("Existing database has no valid schema version. Your database was not changed.");
                    }
                    String[] ddl={
                        "CREATE TABLE SCHEMA_INFO (VERSION INT NOT NULL)",
                        "INSERT INTO SCHEMA_INFO VALUES (1)",
                        "CREATE TABLE PAPERS (ID INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, TITLE VARCHAR(500) NOT NULL, PUBLICATION_YEAR INT NOT NULL, JOURNAL VARCHAR(500) NOT NULL, ABSTRACT_TEXT CLOB NOT NULL, READING_STATUS VARCHAR(12) DEFAULT 'UNREAD' NOT NULL CHECK (READING_STATUS IN ('UNREAD','READING','READ')), FAVOURITE SMALLINT DEFAULT 0 NOT NULL CHECK (FAVOURITE IN (0,1)), CREATED_AT TIMESTAMP NOT NULL, UPDATED_AT TIMESTAMP NOT NULL)",
                        "CREATE TABLE PAPER_AUTHORS (PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), AUTHOR_ORDER INT NOT NULL, AUTHOR_NAME VARCHAR(200) NOT NULL, PRIMARY KEY(PAPER_ID,AUTHOR_ORDER))",
                        "CREATE TABLE PAPER_TAGS (PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), TAG_KEY VARCHAR(600) NOT NULL, TAG_LABEL VARCHAR(200) NOT NULL, PRIMARY KEY(PAPER_ID,TAG_KEY))",
                        "CREATE TABLE READING_NOTES (ID INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, PAPER_ID INT NOT NULL REFERENCES PAPERS(ID), NOTE_TEXT CLOB NOT NULL, CREATED_AT TIMESTAMP NOT NULL, UPDATED_AT TIMESTAMP NOT NULL)",
                        "CREATE TABLE IMPORT_HISTORY (CONTENT_HASH CHAR(64) PRIMARY KEY, IMPORTED_AT TIMESTAMP NOT NULL, IMPORTED_COUNT INT NOT NULL, SKIPPED_COUNT INT NOT NULL)"
                    };
                    try(Statement s=c.createStatement()) {for(String sql:ddl) s.executeUpdate(sql);}
                }
                c.commit();
            } catch(SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }
    @Override public void close() throws SQLException {
        try { DriverManager.getConnection(url+";shutdown=true").close(); }
        catch(SQLException e) { if(!"08006".equals(e.getSQLState()) && !"XJ004".equals(e.getSQLState())) throw e; }
    }
}
