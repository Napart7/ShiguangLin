package app.shiguanglin.local;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Public, read-only GitHub API. Writes are made by the participant on GitHub. */
final class ForestBoard {
    static final String REPO="Napart7/ShiguangLin";
    static final String WEB="https://github.com/"+REPO+"/issues";
    static final String TITLE="时光林 · 我的林地成绩";
    static final String[] TABS={"树木数量","专注时长","持之以恒"};
    private static final String ENDPOINT="https://api.github.com/repos/"+REPO+
        "/issues?state=open&sort=updated&direction=desc&per_page=100&page=";
    private static final Pattern USER=Pattern.compile("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,37}[a-zA-Z0-9])?");
    private static final Pattern NUMBER=Pattern.compile("0|[1-9][0-9]{0,10}");
    static boolean validLogin(String name){
        return name!=null && USER.matcher(name).matches() && !name.contains("--");
    }
    static int rank(int index,long amount,long previous,int previousRank){
        return index>0 && amount==previous?previousRank:index+1;
    }
    static String time(long seconds){
        return String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
    }
    static String value(int tab,long n){return tab==0?n+" 棵":tab==1?time(n):n+" 天";}
    static String report(ForestScore score){
        StringBuilder counts=new StringBuilder();
        for(int n:score.species){if(counts.length()>0)counts.append(',');counts.append(n);}
        return "成活树木 "+score.trees+" 棵 · 专注 "+time(score.seconds)+" · 连续达标 "+score.streak+" 天\n\n"+
            "SGL1|"+score.trees+"|"+score.seconds+"|"+score.streak+"|"+
            (score.lastDay==null?"-":score.lastDay)+"|"+counts;
    }
    static String submitUrl(String body)throws UnsupportedEncodingException{
        return WEB+"/new?title="+URLEncoder.encode(TITLE,"UTF-8").replace("+","%20")
            +"&body="+URLEncoder.encode(body,"UTF-8").replace("+","%20");
    }
    static final class Row {
        final long uid,number,seconds;
        final Instant updated;
        final String login;
        final int trees,days;
        final LocalDate last;
        final int[] species;
        Row(long uid,long number,String login,Instant updated,int trees,long seconds,int days,LocalDate last,int[] species){
            this.uid=uid;this.number=number;this.login=login;this.updated=updated;
            this.trees=trees;this.seconds=seconds;this.days=days;this.last=last;this.species=species;
        }
        long metric(int tab,LocalDate date){
            return tab==0?trees:tab==1?seconds:ForestScore.currentStreak(days,last,date);
        }
        boolean matches(ForestScore score,LocalDate date){
            return seconds==score.seconds && metric(2,date)==score.streak &&
                Objects.equals(score.lastDay,score.streak==0?null:last) && Arrays.equals(species,score.species);
        }
        int favorite(){
            int best=0;
            for(int i=1;i<species.length;i++)if(species[i]>species[best])best=i;
            return best;
        }
    }
    private static long number(String value,long max){
        if(!NUMBER.matcher(value).matches())throw new IllegalArgumentException();
        long n=Long.parseLong(value);
        if(n>max)throw new IllegalArgumentException();
        return n;
    }
    static Row parse(JSONObject issue){
        try{
            if(!TITLE.equals(issue.optString("title")) || !"open".equals(issue.optString("state"))
                || issue.has("pull_request"))return null;
            JSONObject user=issue.getJSONObject("user");
            String login=user.getString("login");
            long uid=user.getLong("id"),no=issue.getLong("number");
            if(!validLogin(login) || !"User".equals(user.optString("type")) || uid<=0 || no<=0)return null;
            Instant changed=Instant.parse(issue.getString("updated_at"));
            LocalDate published=changed.atZone(ForestScore.ZONE).toLocalDate();
            String body=issue.getString("body").replace("\r","").trim();
            if(body.length()>512)return null;
            int start=body.lastIndexOf('\n');
            String[] f=body.substring(start+1).split("\\|",-1);
            if(f.length!=6 || !"SGL1".equals(f[0]))return null;
            int trees=(int)number(f[1],10000000),days=(int)number(f[3],40000);
            long seconds=number(f[2],changed.getEpochSecond());
            if(trees==0 || seconds<60L*trees || seconds>86400L*trees ||
                days*ForestScore.GOAL_MINUTES*60L>seconds)return null;
            LocalDate last="-".equals(f[4])?null:LocalDate.parse(f[4]);
            if((days==0)!=(last==null))return null;
            if(last!=null && (last.isAfter(published) || last.toEpochDay()<days-1L))return null;
            String[] counts=f[5].split(",",-1);
            if(counts.length!=20)return null;
            int[] species=new int[counts.length];
            long total=0;
            for(int i=0;i<counts.length;i++){species[i]=(int)number(counts[i],trees);total+=species[i];}
            if(total!=trees)return null;
            return new Row(uid,no,login,changed,trees,seconds,days,last,species);
        }catch(JSONException|DateTimeException|IllegalArgumentException ignored){return null;}
    }
    static final class Table {
        private final Map<Long,Row> users=new HashMap<>();
        void accept(JSONArray page){
            for(int i=0;i<page.length();i++){
                JSONObject item=page.optJSONObject(i);
                Row row=item==null?null:parse(item);
                if(row==null)continue;
                Row old=users.get(row.uid);
                if(old==null || row.updated.isAfter(old.updated) ||
                    row.updated.equals(old.updated) && row.number>old.number)users.put(row.uid,row);
            }
        }
        List<Row> sorted(int tab,LocalDate date){
            List<Row> result=new ArrayList<>(users.values());
            result.removeIf(r->r.metric(tab,date)==0);
            result.sort((a,b)->{
                int cmp=Long.compare(b.metric(tab,date),a.metric(tab,date));
                return cmp==0?Long.compare(a.uid,b.uid):cmp;
            });
            return result;
        }
        Row byName(String login){
            for(Row r:users.values())if(r.login.equalsIgnoreCase(login))return r;
            return null;
        }
        int count(){return users.size();}
    }
    interface Source { JSONArray read(int page)throws Exception; }
    static Table fetch(Source source)throws Exception{
        Table table=new Table();
        for(int page=1;page<=50;page++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            JSONArray items=source.read(page);
            table.accept(items);
            if(items.length()<100)return table;
        }
        throw new IOException("Too many pages");
    }
    static final class Limited extends IOException {}
    static JSONArray page(int page)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(ENDPOINT+page).openConnection();
        c.setConnectTimeout(9000);c.setReadTimeout(13000);c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setRequestProperty("Accept","application/vnd.github+json");
        c.setRequestProperty("User-Agent","ShiguangLin-Board");
        try{
            int status=c.getResponseCode();
            if(status==403 || status==429)throw new Limited();
            if(status!=200)throw new IOException("HTTP "+status);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] chunk=new byte[16384];
                for(int n;(n=in.read(chunk))!=-1;){
                    if(Thread.currentThread().isInterrupted() || bytes.size()+n>5*1024*1024)throw new IOException();
                    bytes.write(chunk,0,n);
                }
                return new JSONArray(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
}
