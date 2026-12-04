import java.nio.file.*;
import java.time.*;
import java.util.*;
/** Runs against the shaded JAR in an empty working directory. */
public class PackagedProbe {
    public static void main(String[] args)throws Exception {
        Path path=Path.of("data","paperkb-db");int id;
        try(Database db=new Database(path)) {
            db.initialize();PaperService service=new PaperService(new DerbyPaperDao(db),Clock.systemUTC());
            Paper paper=service.add(new PaperDraft("Packaged runtime check",List.of("Alice Chen"),2024,"Journal","Embedded driver works from the packaged JAR.",List.of("Verification")));
            id=paper.id();service.setStatus(id,ReadingStatus.READ);service.setFavourite(id,true);service.addNote(id,"Persists across database restart.");
        }
        try(Database db=new Database(path)) {
            db.initialize();PaperService service=new PaperService(new DerbyPaperDao(db),Clock.systemUTC());Paper p=service.find(id).orElseThrow();
            if(p.status()!=ReadingStatus.READ||!p.favourite()||service.notes(id).size()!=1)throw new AssertionError("Packaged persistence failed");
            System.out.println("PACKAGED_PERSISTENCE_OK");
        }
    }
}
