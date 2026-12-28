package app.shiguanglin.local;
import java.time.*;

final class Entry {
    long start;
    int seconds, species;
    boolean ok;
    String tag,note;
    Entry(long start,int seconds,int species,boolean ok,String tag,String note){
        this.start=start; this.seconds=seconds; this.species=species; this.ok=ok;
        this.tag=tag;this.note=note;
    }
    LocalDateTime date(){return LocalDateTime.ofInstant(Instant.ofEpochMilli(start),ZoneId.systemDefault());}
}
