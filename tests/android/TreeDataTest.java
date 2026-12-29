package app.shiguanglin.local;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE, sdk=35)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class TreeDataTest {
    private Context ctx;
    private Records records;
    @Before public void setup(){
        ctx=RuntimeEnvironment.getApplication();
        assertEquals(35,Build.VERSION.SDK_INT);
        ctx.deleteDatabase("grove.db");
        records=new Records(ctx);
    }
    @After public void tearDown(){
        records.close();
        ctx.deleteDatabase("grove.db");
    }
    @Test public void oldDatabase() throws Exception {
        try(SQLiteDatabase db=ctx.openOrCreateDatabase("grove.db",Context.MODE_PRIVATE,null)){
            db.execSQL("CREATE TABLE trees(start INTEGER PRIMARY KEY, seconds INTEGER NOT NULL, species INTEGER NOT NULL, ok INTEGER NOT NULL, tag TEXT NOT NULL, note TEXT NOT NULL)");
            db.execSQL("INSERT INTO trees VALUES(1,60,0,1,'学习','第一棵树')");
            db.execSQL("INSERT INTO trees VALUES(2,8,7,0,'阅读','未完成')");
            db.execSQL("INSERT INTO trees VALUES(3,67,0,1,'工作','第二棵树')");
            db.setVersion(1);
        }
        assertEquals(2,records.getReadableDatabase().getVersion());
        assertEquals(3,records.all().size());
        assertEquals("",records.find(1).name);
        assertEquals("第一棵树",records.find(1).note);
        assertEquals("阅读",records.find(2).tag);
        assertEquals(67,records.find(3).seconds);
        assertEquals(7,records.find(2).species);
        assertTrue(records.rename(1,"  小\n鲸🐋  "));
        assertFalse(records.rename(2,"不可命名"));
        assertFalse(records.rename(99,"不存在"));
        assertNull(records.find(99));
        assertEquals("",records.find(2).name);
        assertEquals("",records.find(3).name);
        records.close();
        records=new Records(ctx);
        Entry e=records.find(1);
        assertEquals("小鲸🐋",e.name);
        assertEquals("学习",e.tag);
        e.note="新的笔记";
        records.put(e);
        assertEquals("小鲸🐋",records.find(1).name);
        assertTrue(records.rename(1,"　 "));
        assertEquals("",records.find(1).name);
        assertEquals("新的笔记",records.find(1).note);
        records.delete(1);
        assertFalse(records.rename(1,"删除后重命名"));
        assertNull(records.find(1));
        assertEquals(2,records.all().size());
    }
    private int merge(String rows) throws Exception {
        return records.merge(new ByteArrayInputStream(rows.getBytes(StandardCharsets.UTF_8)));
    }
    private String save() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        records.exportTo(out);
        return out.toString("UTF-8");
    }
    @Test public void backupRoundtrip() throws Exception {
        String old="GROVE-1\n[1,180,0,true,\"学习\",\"晚安\"]\n[2,47,4,false,\"阅读\",\"一\"]\n";
        assertEquals(2,merge(old));
        assertEquals("",records.find(1).name);
        String name="🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳";
        for(int i=0;i<20;++i)records.put(new Entry(100+i,60+i,i,true,"阅读","云 \n \"鲸\" \\ 树",i==19?name:"树 "+i));
        assertTrue(records.rename(1,"月亮🌙"));
        String backup=save();
        assertEquals(0,merge(old));
        assertEquals("月亮🌙",records.find(1).name);
        assertEquals(0,merge(backup));
        assertEquals(22,records.all().size());
        records.close();
        ctx.deleteDatabase("grove.db");
        records=new Records(ctx);
        assertEquals(22,merge(backup));
        assertEquals(backup,save());
        assertEquals(0,merge(backup));
        assertEquals(119,records.all().get(0).start);
        assertEquals("月亮🌙",records.find(1).name);
        assertEquals(name,records.find(119).name);
        assertEquals("云 \n \"鲸\" \\ 树",records.find(119).note);
        for(int i=0;i<20;++i)assertEquals(i,records.find(100+i).species);
    }
    @Test public void rejectCorruptBackupAtomically() throws Exception {
        String prefix="GROVE-1\n[1,60,19,true,\"学习\",\"笔记\",\"云鲸\"]\n";
        for(String row:new String[]{
            "[2,60,20,true,\"学习\",\"新\"]",
            "[2,60,-1,true,\"学习\",\"新\"]",
            "[2,60,0,true,\"学习\",\"新\",\"12345678901234567\"]",
            "[2,60,0,true,\"学习\",\"新\",42]"}){
            try{merge(prefix+row+"\n");fail("bad row accepted");}
            catch(IOException expected){}
            assertTrue(records.all().isEmpty());
        }
        assertEquals(2,merge(prefix+"[2,5,19,false,\"阅读\",\"笔记\",\"假名\"]\n"));
        assertEquals("",records.find(2).name);
        assertFalse(records.rename(2,"无效"));
    }
}
