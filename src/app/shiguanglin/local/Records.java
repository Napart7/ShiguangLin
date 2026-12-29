package app.shiguanglin.local;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;
import java.io.*;

final class Records extends SQLiteOpenHelper {
    private static final String[] COLUMNS={"start","seconds","species","ok","tag","note","name"};
    Records(Context c){super(c,"grove.db",null,2);}
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE trees(start INTEGER PRIMARY KEY, seconds INTEGER NOT NULL, species INTEGER NOT NULL, ok INTEGER NOT NULL, tag TEXT NOT NULL, note TEXT NOT NULL, name TEXT NOT NULL DEFAULT '')");
    }
    public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion<2)db.execSQL("ALTER TABLE trees ADD COLUMN name TEXT NOT NULL DEFAULT ''");
    }
    private static ContentValues values(Entry e){
        ContentValues v=new ContentValues();
        v.put("start",e.start);v.put("seconds",e.seconds);v.put("species",e.species);
        v.put("ok",e.ok?1:0);v.put("tag",e.tag);v.put("note",e.note);
        v.put("name",e.ok?Entry.cleanName(e.name):"");
        return v;
    }
    private static Entry read(Cursor c){
        return new Entry(c.getLong(0),c.getInt(1),c.getInt(2),c.getInt(3)==1,c.getString(4),c.getString(5),c.getString(6));
    }
    void put(Entry e){
        getWritableDatabase().replaceOrThrow("trees",null,values(e));
    }
    Entry find(long start){
        try(Cursor c=getReadableDatabase().query("trees",COLUMNS,"start=?",new String[]{Long.toString(start)},null,null,null)){
            return c.moveToFirst()?read(c):null;
        }
    }
    boolean rename(long start,String name){
        ContentValues change=new ContentValues();
        change.put("name",Entry.cleanName(name));
        return getWritableDatabase().update("trees",change,"start=? AND ok=1",new String[]{Long.toString(start)})==1;
    }
    void delete(long start){
        getWritableDatabase().delete("trees","start=?",new String[]{Long.toString(start)});
    }
    List<Entry> all(){
        List<Entry> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("trees",COLUMNS,null,null,null,null,"start DESC")){
            while(c.moveToNext())out.add(read(c));
        }
        return out;
    }
    void exportTo(OutputStream out) throws Exception {
        try(Writer w=new BufferedWriter(new OutputStreamWriter(out,"UTF-8"))){
            w.write("GROVE-1\n");
            for(Entry e:all()){
                JSONArray row=new JSONArray().put(e.start).put(e.seconds).put(e.species).put(e.ok).put(e.tag).put(e.note);
                // Keep the original six fields in place for pre-naming backups.
                if(!e.name.isEmpty())row.put(e.name);
                w.write(row.toString());w.write('\n');
            }
        }
    }
    int merge(InputStream in) throws Exception {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try(BufferedReader b=new BufferedReader(new InputStreamReader(in,"UTF-8"))){
            if(!"GROVE-1".equals(b.readLine()))throw new IOException();
            String line;
            int count=0;
            while((line=b.readLine())!=null){
                if(line.length()>8192)throw new IOException();
                JSONArray a=new JSONArray(line);
                if(a.length()>6 && !(a.get(6) instanceof String))throw new IOException();
                String name=a.length()>6?a.getString(6):"";
                if(name.codePointCount(0,name.length())>Entry.NAME_LIMIT)throw new IOException();
                Entry e=new Entry(a.getLong(0),a.getInt(1),a.getInt(2),a.getBoolean(3),a.getString(4),a.getString(5),name);
                if(e.start<1 || e.start>System.currentTimeMillis()+86400000 || e.seconds<0 || e.seconds>86400 ||
                    e.species<0 || e.species>=Grove.TREES.length || e.tag.trim().isEmpty() || e.tag.length()>16 || e.note.length()>500)
                    throw new IOException();
                if(db.insertWithOnConflict("trees",null,values(e),SQLiteDatabase.CONFLICT_IGNORE)!=-1)count++;
            }
            db.setTransactionSuccessful();
            return count;
        }finally{db.endTransaction();}
    }
}
