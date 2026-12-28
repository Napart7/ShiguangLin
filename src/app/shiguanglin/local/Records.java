package app.shiguanglin.local;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;
import java.io.*;

final class Records extends SQLiteOpenHelper {
    Records(Context c){super(c,"grove.db",null,1);}
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE trees(start INTEGER PRIMARY KEY, seconds INTEGER NOT NULL, species INTEGER NOT NULL, ok INTEGER NOT NULL, tag TEXT NOT NULL, note TEXT NOT NULL)");
    }
    public void onUpgrade(SQLiteDatabase db,int a,int b){}
    void put(Entry e){
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO trees VALUES(?,?,?,?,?,?)",
          new Object[]{e.start,e.seconds,e.species,e.ok?1:0,e.tag,e.note});
    }
    void delete(long start){
        getWritableDatabase().delete("trees","start=?",new String[]{Long.toString(start)});
    }
    List<Entry> all(){
        List<Entry> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM trees ORDER BY start DESC",null)){
            while(c.moveToNext())out.add(new Entry(c.getLong(0),c.getInt(1),c.getInt(2),c.getInt(3)==1,c.getString(4),c.getString(5)));
        }
        return out;
    }
    void exportTo(OutputStream out) throws Exception {
        try(Writer w=new BufferedWriter(new OutputStreamWriter(out,"UTF-8"))){
            w.write("GROVE-1\n");
            for(Entry e:all()){
                JSONArray row=new JSONArray().put(e.start).put(e.seconds).put(e.species).put(e.ok).put(e.tag).put(e.note);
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
                Entry e=new Entry(a.getLong(0),a.getInt(1),a.getInt(2),a.getBoolean(3),a.getString(4),a.getString(5));
                if(e.start<1 || e.start>System.currentTimeMillis()+86400000 || e.seconds<0 || e.seconds>86400 ||
                    e.species<0 || e.species>=8 || e.tag.trim().isEmpty() || e.tag.length()>16 || e.note.length()>500)
                    throw new IOException();
                ContentValues v=new ContentValues();
                v.put("start",e.start);v.put("seconds",e.seconds);v.put("species",e.species);
                v.put("ok",e.ok?1:0);v.put("tag",e.tag);v.put("note",e.note);
                if(db.insertWithOnConflict("trees",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1)count++;
            }
            db.setTransactionSuccessful();
            return count;
        }finally{db.endTransaction();}
    }
}
