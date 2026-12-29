package app.shiguanglin.local;

import java.time.*;
import java.util.*;
import java.net.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static app.shiguanglin.local.ForestBoard.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=35)
public class ForestBoardTest {
    final LocalDate today=LocalDate.of(2026,12,29);
    private ForestScore score(){
        Instant end=Instant.parse("2026-12-29T06:00:00Z");
        Entry a=new Entry(end.minusSeconds(3600).toEpochMilli(),3600,19,true,"PRIVATE_TAG","HIDDEN_MEMO","SECRET_NAME");
        Entry b=new Entry(end.minusSeconds(86400+3600).toEpochMilli(),3600,6,true,"other","private");
        return ForestScore.from(Arrays.asList(a,b),end);
    }
    private JSONObject issue(int id,int n,int total,int seconds,int days)throws Exception{
        String body="SGL1|"+total+"|"+seconds+"|"+days+"|"+(days==0?"-":"2026-12-29")+"|"+total;
        for(int k=1;k<20;k++)body+=",0";
        return new JSONObject().put("number",n).put("title",TITLE).put("state","open")
            .put("user",new JSONObject().put("id",id).put("login","grower-"+id).put("type","User"))
            .put("updated_at","2026-12-29T07:00:00Z").put("body",body);
    }
    @Test public void publicSummaryOnly()throws Exception{
        ForestScore score=score();
        String payload=report(score);
        assertFalse(payload.contains("PRIVATE_TAG"));assertFalse(payload.contains("SECRET_NAME"));
        assertFalse(payload.contains("HIDDEN_MEMO"));assertFalse(payload.contains("private"));
        assertFalse(payload.contains("2026-12-28"));assertFalse(payload.contains("06:00:00"));
        URL url=new URL(submitUrl(payload));
        assertEquals("https",url.getProtocol());assertEquals("github.com",url.getHost());
        assertEquals("/Napart7/ShiguangLin/issues/new",url.getPath());
        assertEquals("title="+TITLE+"&body="+payload,URLDecoder.decode(url.getQuery(),"UTF-8"));
        Row row=parse(issue(7,1,2,7200,2).put("body",payload.replace("\n","\r\n")));
        assertNotNull(row);assertEquals("grower-7",row.login);assertEquals(7,row.uid);
        assertTrue(row.matches(score,today));assertEquals(1,row.species[19]);assertEquals(1,row.species[6]);
        assertEquals(2,row.metric(2,today.plusDays(1)));assertEquals(0,row.metric(2,today.plusDays(2)));
        assertEquals("2:00:00",time(7200));assertEquals("30:03:04",time(108184));
    }
    @Test public void exactCriteriaAndTies()throws Exception{
        Table table=new Table();
        table.accept(new JSONArray().put(issue(9,1,4,4500,1)).put(issue(2,2,3,3600,0))
            .put(issue(3,3,4,10800,2)).put(issue(8,4,1,12000,1)));
        List<Row> count=table.sorted(0,today);
        assertEquals(4,count.size());assertEquals(3,count.get(0).uid);assertEquals(9,count.get(1).uid);
        assertEquals(2,count.get(2).uid);assertEquals(8,count.get(3).uid);
        long before=-1;int place=0;
        for(int i=0;i<4;i++){
            long score=count.get(i).metric(0,today);
            place=rank(i,score,before,place);before=score;
            assertEquals(new int[]{1,1,3,4}[i],place);
        }
        assertEquals(8,table.sorted(1,today).get(0).uid);
        assertEquals(3,table.sorted(2,today).size());assertEquals(3,table.sorted(2,today).get(0).uid);
        assertTrue(table.sorted(2,today.plusDays(2)).isEmpty());
        assertEquals(4,table.sorted(0,today.plusDays(2)).size());
    }
    @Test public void paginationLatestByAccountAndWithdrawal()throws Exception{
        JSONArray first=new JSONArray();
        for(int i=0;i<99;i++)first.put(new JSONObject().put("title","Feedback"));
        first.put(issue(5,2,6,3600,1).put("updated_at","2026-12-29T08:00:00Z"));
        JSONObject earlier=issue(5,3,15,7200,1);
        Table table=fetch(n->n==1?first:new JSONArray().put(earlier).put(issue(4,9,1,60,0)));
        assertEquals(2,table.count());assertEquals(6,table.byName("GROWER-5").trees);
        table.accept(new JSONArray().put(issue(5,4,1,180,0).put("updated_at","2026-12-29T09:00:00Z")));
        assertEquals(1,table.byName("grower-5").trees);assertEquals(2,table.count());
        Table inactive=fetch(n->new JSONArray().put(earlier.put("state","closed")));
        assertEquals(0,inactive.count());
        assertThrows(java.io.IOException.class,()->fetch(n->{if(n==1)return first;throw new java.io.IOException();}));
    }
    @Test public void rejectUnrelatedMalformedAndImpossible()throws Exception{
        assertTrue(validLogin("Napart7"));assertFalse(validLogin("a/b"));assertFalse(validLogin("@a"));assertFalse(validLogin("a--b"));
        assertNull(parse(issue(2,7,1,60,0).put("pull_request",new JSONObject())));
        assertNull(parse(issue(1,4,1,60,0).put("title","unrelated")));
        JSONObject bot=issue(2,7,1,60,0);bot.getJSONObject("user").put("type","Bot");assertNull(parse(bot));
        assertNull(parse(issue(2,1,2,119,0)));
        assertNull(parse(issue(2,1,0,100,0)));assertNull(parse(issue(2,1,1,86401,0)));
        assertNull(parse(issue(2,1,1,3599,1)));assertNull(parse(issue(2,1,1,3600,2)));
        JSONObject original=issue(2,1,4,3600,1);
        String valid=original.getString("body");
        for(String body:new String[]{valid+"|1",valid.replace("2026-12-29","2026-12-30"),
                valid.replace("2026-12-29","-"),valid.replace("|4,","|1,"),valid.replace("|4,","|-4,"),
                valid.replace("|3600|","|99999999999999999999999|"),"SGL1|1|3600|1|2026-12-29|1",
                valid.replace("SGL1","SGL2"),"not a score",""}){
            assertNull(body,parse(original.put("body",body)));
        }
    }
}
