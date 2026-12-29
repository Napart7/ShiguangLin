package app.shiguanglin.local;
import java.time.*;

final class Entry {
    static final int NAME_LIMIT=16;
    long start;
    int seconds, species;
    boolean ok;
    String tag,note,name;
    Entry(long start,int seconds,int species,boolean ok,String tag,String note){
        this(start,seconds,species,ok,tag,note,"");
    }
    Entry(long start,int seconds,int species,boolean ok,String tag,String note,String name){
        this.start=start; this.seconds=seconds; this.species=species; this.ok=ok;
        this.tag=tag;this.note=note;this.name=ok?cleanName(name):"";
    }
    // An empty name follows the species label. Count code points so emoji stay intact.
    static String cleanName(String raw){
        if(raw==null || raw.isEmpty())return "";
        StringBuilder out=new StringBuilder();
        int count=0,end=0;
        for(int i=0;i<raw.length() && count<NAME_LIMIT;){
            int cp=raw.codePointAt(i);
            i+=Character.charCount(cp);
            if(Character.isISOControl(cp) || cp==0x2028 || cp==0x2029 ||
                Character.getType(cp)==Character.SURROGATE)continue;
            boolean blank=Character.isWhitespace(cp) || Character.isSpaceChar(cp);
            if(blank && count==0)continue;
            out.appendCodePoint(cp);
            count++;
            if(!blank)end=out.length();
        }
        return out.substring(0,end);
    }
    LocalDateTime date(){return LocalDateTime.ofInstant(Instant.ofEpochMilli(start),ZoneId.systemDefault());}
}
