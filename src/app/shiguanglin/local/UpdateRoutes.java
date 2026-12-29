package app.shiguanglin.local;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static app.shiguanglin.local.UpdateCheck.Problem;

/** A single user-initiated check. Only the relay names below can be HTTP destinations. */
final class UpdateRoutes {
    private enum Relay {
        PRIMARY("gh-proxy.org"), SECONDARY("gh-proxy.com"), HK("hk.gh-proxy.org"),
        CDN("cdn.gh-proxy.org"), EDGE("edgeone.gh-proxy.org"), FILES("ghproxy.net");
        final String host;
        Relay(String host){this.host=host;}
    }
    private static final String LATEST="https://api.github.com/repos/Napart7/ShiguangLin/releases/latest";
    private static final String RELEASE="https://github.com/Napart7/ShiguangLin/releases/download/";
    private static final int MAX_META=1024*1024, MAX_BYTES=128*1024*1024;
    private static final int CONNECT_MS=4000, READ_MS=5000;
    private static final int CHECK_MS=7500, GRACE_MS=600, PREFIX_MS=6500;
    private static final int PREFIX_BYTES=32*1024, DOWNLOAD_MS=240000;

    interface Open {HttpsURLConnection open(URL url)throws IOException;}
    private final String current;
    private final Open opener;
    private volatile boolean cancelled;
    private volatile Batch active;

    UpdateRoutes(String current,Open opener){this.current=current;this.opener=opener;}
    void cancel(){
        cancelled=true;
        Batch b=active;
        // Android can do socket I/O in disconnect(). Keep it off the activity thread.
        if(b!=null)new Thread(()->b.stopExcept(null),"CancelUpdate").start();
    }
    void checkCancelled()throws InterruptedIOException{
        if(cancelled || Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    }
    private static long now(){return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());}

    static final class Release {
        final String tag,source,digest;
        final long size;
        private Release(JSONObject data)throws JSONException,IOException{
            tag=data.getString("tag_name");
            if(!ReleaseVersion.valid(tag) || !Boolean.FALSE.equals(data.get("draft")) ||
                    !Boolean.FALSE.equals(data.get("prerelease")))throw new IOException();
            JSONArray files=data.getJSONArray("assets");
            JSONObject apk=null;
            for(int i=0;i<files.length();i++){
                JSONObject item=files.getJSONObject(i);
                String name=item.optString("name");
                if(ReleaseVersion.apk(name,tag)){
                    apk=item;
                    if("ShiguangLin.apk".equals(name))break;
                }
            }
            if(apk==null || !"uploaded".equals(apk.optString("state")))throw new IOException();
            source=RELEASE+tag+"/"+apk.getString("name");
            size=apk.getLong("size");
            digest=apk.getString("digest").toLowerCase(Locale.ROOT);
            if(!source.equals(apk.getString("browser_download_url")) || size<4 || size>MAX_BYTES ||
                    !digest.matches("sha256:[0-9a-f]{64}"))throw new IOException();
        }
    }

    private final class Attempt implements Callable<Attempt> {
        final Relay relay;
        final Release target;
        volatile HttpsURLConnection connection;
        volatile boolean stopped;
        Release result;
        volatile InputStream stream;
        byte[] prefix;
        boolean ready;

        Attempt(Relay relay,Release target){
            this.relay=relay;this.target=target;
        }
        void check()throws InterruptedIOException{
            checkCancelled();
            if(stopped)throw new InterruptedIOException();
        }
        synchronized void stop(){
            stopped=true;
            if(connection!=null){
                connection.disconnect();
                connection=null;
            }
            if(stream!=null){
                try{stream.close();}catch(IOException ignored){}
                stream=null;
            }
        }
        @Override public Attempt call(){
            try{
                check();
                String path=target==null?LATEST+"?check="+System.currentTimeMillis()/60000:target.source;
                HttpsURLConnection c=opener.open(new URL("https://"+relay.host+"/"+path));
                connection=c;
                check();
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setConnectTimeout(CONNECT_MS);
                c.setReadTimeout(READ_MS);
                c.setRequestProperty("Accept-Encoding","identity");
                c.setRequestProperty("User-Agent","ShiguangLin/"+current);
                if(target==null)c.setRequestProperty("Cache-Control","no-cache");
                check();
                if(c.getResponseCode()!=200)throw new IOException();
                check();
                long length=c.getContentLengthLong();
                if(target==null){
                    if(length>MAX_META)throw new IOException();
                    try(InputStream in=c.getInputStream()){
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                        byte[] chunk=new byte[8192];
                        for(int n;(n=in.read(chunk))!=-1;){
                            check();
                            if(bytes.size()+n>MAX_META)throw new IOException();
                            bytes.write(chunk,0,n);
                        }
                        result=new Release(new JSONObject(bytes.toString("UTF-8")));
                    }
                }else{
                    if(length>=0 && length!=target.size)throw new IOException();
                    // Race real GETs. The winner keeps its stream, including the bytes already read.
                    InputStream in=c.getInputStream();
                    stream=in;
                    prefix=new byte[(int)Math.min(target.size,PREFIX_BYTES)];
                    for(int offset=0;offset<prefix.length;){
                        check();
                        int n=in.read(prefix,offset,prefix.length-offset);
                        if(n<0)throw new EOFException();
                        offset+=n;
                    }
                    check();
                    if(prefix[0]!='P' || prefix[1]!='K' || prefix[2]!=3 || prefix[3]!=4)
                        throw new IOException();
                }
                ready=true;
            }catch(IOException|JSONException ignored){
                // A bad response eliminates only this relay.
            }finally{
                if(target==null || !ready)stop();
            }
            return this;
        }
    }

    /** Queries and downloads have independent races. A losing stream never writes to disk. */
    private final class Batch implements AutoCloseable {
        final ExecutorService pool;
        final CompletionService<Attempt> completed;
        final List<Attempt> attempts=new CopyOnWriteArrayList<>();
        int pending;

        Batch(int parallelism){
            pool=Executors.newFixedThreadPool(parallelism);
            completed=new ExecutorCompletionService<>(pool);
            active=this;
        }
        void start(Relay relay,Release target)throws IOException{
            checkCancelled();
            Attempt request=new Attempt(relay,target);
            attempts.add(request);
            checkCancelled();
            completed.submit(request);
            pending++;
        }
        Attempt next(long deadline)throws IOException{
            try{
                while(pending>0){
                    checkCancelled();
                    long left=deadline-now();
                    if(left<=0)break;
                    Future<Attempt> f=completed.poll(Math.min(150,left),TimeUnit.MILLISECONDS);
                    if(f!=null){pending--;return f.get();}
                }
                return null;
            }catch(InterruptedException e){
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }catch(ExecutionException e){throw new IOException(e.getCause());}
        }
        void stopExcept(Attempt winner){
            for(Attempt a:attempts)if(a!=winner)a.stop();
        }
        @Override public void close(){
            active=null;
            pool.shutdownNow();
            stopExcept(null);
        }
    }

    Release latest()throws IOException{
        Relay[] checks={Relay.PRIMARY,Relay.SECONDARY,Relay.HK,Relay.CDN,Relay.EDGE};
        long deadline=now()+CHECK_MS, backup=now()+750;
        long firstReply=0;
        Release best=null;
        boolean conflict=false;
        try(Batch b=new Batch(checks.length)){
            int index=0;
            b.start(checks[index++],null);
            b.start(checks[index++],null);
            while(b.pending>0){
                boolean canAdd=index<checks.length && (best==null ||
                    (ReleaseVersion.compare(best.tag,current)==0 && b.pending<=1));
                Attempt a=b.next(canAdd?Math.min(deadline,backup):deadline);
                if(a==null || !a.ready || ReleaseVersion.compare(a.result.tag,current)<0){
                    if(canAdd && now()<deadline){
                        b.start(checks[index++],null);
                        backup=now()+750;
                    }else if(a==null)break;
                    continue;
                }
                Release r=a.result;
                // A lone "current" result may be cached. Cross-check a backup before reporting it.
                if(best==null){
                    firstReply=now();
                    if(ReleaseVersion.compare(r.tag,current)==0){
                        if(b.pending<2 && index<checks.length)b.start(checks[index++],null);
                        deadline=Math.min(deadline,firstReply+2*GRACE_MS);
                        backup=firstReply+GRACE_MS;
                    }else deadline=Math.min(deadline,firstReply+GRACE_MS);
                }else deadline=Math.min(deadline,firstReply+GRACE_MS);
                if(best==null || ReleaseVersion.compare(r.tag,best.tag)>0){
                    best=r;conflict=false;
                }else if(ReleaseVersion.compare(r.tag,best.tag)==0 &&
                        (r.size!=best.size || !r.digest.equals(best.digest)))conflict=true;
            }
        }
        checkCancelled();
        if(best==null)throw new Problem("暂时无法通过中转站获取正式版，请检查网络后重试");
        if(conflict)throw new Problem("中转站返回的安装包信息不一致，请稍后重试");
        return best;
    }

    private static String hash(byte[] bytes){
        StringBuilder out=new StringBuilder("sha256:");
        for(byte b:bytes)out.append(Integer.toHexString(256+(b&255)).substring(1));
        return out.toString();
    }
    private void transfer(Attempt a,File temp,UpdateCheck.Progress progress,boolean another,long deadline)
            throws IOException,NoSuchAlgorithmException{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        long window=now(),previous=0,count=0;
        Release apk=a.target;
        String label="正在下载 "+apk.tag+"  ·  ";
        byte[] chunk=new byte[65536];
        try(FileOutputStream out=new FileOutputStream(temp)){
            InputStream in=a.stream;
            a.check();
            int shown=-1;
            byte[] data=a.prefix;
            for(int n=data.length;n!=-1;n=in.read(chunk)){
                a.check();
                count+=n;
                if(count>apk.size)throw new IOException();
                try{out.write(data,0,n);}
                catch(IOException e){throw new Problem("无法保存安装包，请检查存储空间");}
                sha.update(data,0,n);
                data=chunk;
                long time=now();
                if(time>deadline)throw new SocketTimeoutException();
                if(another && time-window>=8000){
                    if(count-previous<32*1024*(time-window)/1000 && apk.size-count>256*1024)
                        throw new SocketTimeoutException();
                    previous=count;window=time;
                }
                int pct=(int)(100*count/apk.size);
                if(pct!=shown){
                    progress.show(label+pct+"%\n"+a.relay.host,pct);
                    shown=pct;
                }
            }
        }
        if(count!=apk.size || !hash(sha.digest()).equals(apk.digest))throw new IOException();
    }

    void download(Release apk,File temp,UpdateCheck.Progress progress)throws Exception{
        Queue<Relay> remaining=new ArrayDeque<>(Arrays.asList(Relay.values()));
        long end=now()+DOWNLOAD_MS;
        boolean retry=false;
        while(!remaining.isEmpty() && now()<end){
            checkCancelled();
            progress.show(retry?"线路异常，正在自动换线":"发现 "+apk.tag+"，正在选择下载线路", -1);
            retry=true;
            try(Batch b=new Batch(2)){
                // Leave a head start for a fast network to avoid a second GET where possible.
                long deadline=Math.min(end,now()+PREFIX_MS);
                b.start(remaining.remove(),apk);
                Attempt a=b.next(now()+200);
                while(a==null || !a.ready){
                    if(!remaining.isEmpty() && now()<deadline)b.start(remaining.remove(),apk);
                    a=b.next(deadline);
                    if(a==null)break;
                }
                if(a==null)continue;
                // Keep an unfinished or valid runner-up as a fallback for a stalled transfer.
                for(Attempt other:b.attempts)
                    if(other!=a && !other.stopped)remaining.add(other.relay);
                b.stopExcept(a);
                checkCancelled();
                try{
                    transfer(a,temp,progress,!remaining.isEmpty(),end);
                    checkCancelled();
                    return;
                }catch(Problem|FileNotFoundException storage){
                    throw storage;
                }catch(IOException e){
                    checkCancelled();
                    if(!temp.delete() && temp.exists())throw new Problem("无法清理下载文件，请检查存储空间");
                }
            }
        }
        checkCancelled();
        throw new Problem("所有下载线路均失败或文件校验未通过，请稍后重试");
    }
}
