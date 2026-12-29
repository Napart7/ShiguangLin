package app.shiguanglin.local;

public final class EntryTest {
    private static void eq(String actual,String expected){
        if(!expected.equals(actual))throw new AssertionError("Expected ["+expected+"], got ["+actual+"]");
    }
    public static void main(String[] args){
        eq(Entry.cleanName(null),"");
        eq(Entry.cleanName(" \t\n　\u00a0"),"");
        eq(Entry.cleanName("　晨\r\n间 花园\u2028\u2029 "),"晨间 花园");
        eq(Entry.cleanName("小\ud800鲸\udc00鱼"),"小鲸鱼");
        String whales="🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳🐳";
        eq(Entry.cleanName("　"+whales+"🐳"),whales);
        eq(Entry.cleanName("一二三四五六七八九十甲乙丙丁戊 己"),"一二三四五六七八九十甲乙丙丁戊");
        eq(Entry.cleanName("一二三四五六七八九十甲乙丙丁戊🌿花"),"一二三四五六七八九十甲乙丙丁戊🌿");
        eq(new Entry(1,60,0,true,"学习","笔记").name,"");
        eq(new Entry(2,55,19,false,"学习","","不能命名").name,"");
        Entry named=new Entry(3,60,19,true,"阅读","海洋"," 小鲸 🐋 ");
        eq(named.name,"小鲸 🐋");
        eq(named.tag,"阅读");eq(named.note,"海洋");
        System.out.println("Tree name checks passed");
    }
}
