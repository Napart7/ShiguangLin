package app.shiguanglin.local;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.HttpsURLConnection;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=35)
public class UpdateRoutesTest {
    private static final String LATEST="/https://api.github.com/repos/Napart7/ShiguangLin/releases/latest";
    private static final String BASE="https://github.com/Napart7/ShiguangLin/releases/download/";
    private static final String APK="ShiguangLin.apk";
    private static final List<String> HOSTS=Arrays.asList("gh-proxy.org","gh-proxy.com",
        "hk.gh-proxy.org","cdn.gh-proxy.org","edgeone.gh-proxy.org");
    private final byte[] bytes=new byte[192*1024];
    private final Queue<String> unsafe=new ConcurrentLinkedQueue<>();
    private String digest;
    private File temp;
    private UpdateRoutes routes;

    @Before public void prepare()throws Exception{
        new Random(17).nextBytes(bytes);
        bytes[0]='P';bytes[1]='K';bytes[2]=3;bytes[3]=4;
        digest=checksum(bytes);
        temp=File.createTempFile("relay-",".part");
    }
    private static String checksum(byte[] data)throws Exception{
        StringBuilder hash=new StringBuilder("sha256:");
        for(byte b:MessageDigest.getInstance("SHA-256").digest(data))
            hash.append(String.format(Locale.ROOT,"%02x",b&255));
        return hash.toString();
    }
    @After public void cleanup(){
        if(routes!=null)routes.cancel();
        if(temp!=null)temp.delete();
        assertTrue(unsafe.toString(),unsafe.isEmpty());
    }
    private byte[] release(String tag,String hash){
        return ("{\"tag_name\":\""+tag+"\",\"draft\":false,\"prerelease\":false,\"assets\":[{"+
            "\"name\":\""+APK+"\",\"state\":\"uploaded\",\"browser_download_url\":\""+BASE+tag+"/"+APK+
            "\",\"size\":"+bytes.length+",\"digest\":\""+hash+"\"}]}").getBytes(StandardCharsets.UTF_8);
    }
    private class Reply extends HttpsURLConnection {
        final int status;
        final byte[] data;
        Reply(URL url,int status,byte[] data){super(url);this.status=status;this.data=data;}
        @Override public int getResponseCode()throws IOException{
            if(getInstanceFollowRedirects() || getConnectTimeout()<=0 || getReadTimeout()<=0)
                unsafe.add("connection settings "+url);
            return status;
        }
        @Override public String getHeaderField(String name){
            if("Location".equalsIgnoreCase(name) && status==302)return BASE+"v1.7/"+APK;
            if("Content-Length".equalsIgnoreCase(name))return Integer.toString(data.length);
            if("Content-Type".equalsIgnoreCase(name))return url.getPath().equals(LATEST)
                ?"application/json":"application/octet-stream";
            return null;
        }
        @Override public InputStream getInputStream(){return new ByteArrayInputStream(data);}
        @Override public void disconnect(){}
        @Override public boolean usingProxy(){return false;}
        @Override public void connect(){}
        @Override public String getCipherSuite(){return null;}
        @Override public Certificate[] getLocalCertificates(){return null;}
        @Override public Certificate[] getServerCertificates(){return null;}
    }
    // Check every attempted URL here, including losing requests whose exceptions may be ignored.
    private UpdateRoutes start(UpdateRoutes.Open replies){
        routes=new UpdateRoutes("1.6",url->{
            boolean meta=LATEST.equals(url.getPath());
            boolean allowed=HOSTS.contains(url.getHost()) || (!meta && "ghproxy.net".equals(url.getHost()));
            boolean path=meta ? String.valueOf(url.getQuery()).matches("check=[0-9]+")
                : ("/"+BASE+"v1.7/"+APK).equals(url.getFile());
            if(!allowed || !path || !"https".equals(url.getProtocol()) || url.getPort()!=-1
                    || url.getUserInfo()!=null || url.getRef()!=null){
                unsafe.add(url.toString());
                throw new IOException("unexpected URL");
            }
            return replies.open(url);
        });
        return routes;
    }
    private void fetch(UpdateRoutes.Open files)throws Exception{
        UpdateRoutes r=start(url->LATEST.equals(url.getPath())
            ?new Reply(url,200,release("v1.7",digest)):files.open(url));
        r.download(r.latest(),temp,(message,percent)->{});
    }
    private static void await(CountDownLatch latch)throws IOException{
        try{
            if(!latch.await(3,TimeUnit.SECONDS))throw new SocketTimeoutException();
        }catch(InterruptedException e){throw new InterruptedIOException();}
    }

    @Test public void parallelChecksCollectNewerReleaseAfterStaleReply()throws Exception{
        CountDownLatch started=new CountDownLatch(2),stale=new CountDownLatch(1);
        AtomicBoolean first=new AtomicBoolean(true);
        UpdateRoutes.Release result=start(url->{
            boolean old=first.getAndSet(false);
            started.countDown();
            await(started);
            if(old)return new Reply(url,200,release("v1.6",digest)){
                @Override public void disconnect(){stale.countDown();}
            };
            await(stale);
            return new Reply(url,200,release("v1.7",digest));
        }).latest();
        assertEquals("v1.7",result.tag);
        assertEquals(bytes.length,result.size);
        assertEquals(digest,result.digest);
    }
    @Test public void oneCurrentResultAndUnavailablePeerStillFindBackup()throws Exception{
        CountDownLatch answer=new CountDownLatch(1);
        UpdateRoutes.Release result=start(url->{
            if("gh-proxy.org".equals(url.getHost()))return new Reply(url,200,release("v1.6",digest)){
                @Override public void disconnect(){answer.countDown();}
            };
            await(answer);
            if("gh-proxy.com".equals(url.getHost()))throw new SocketTimeoutException();
            return new Reply(url,200,release("v1.7",digest));
        }).latest();
        assertEquals("v1.7",result.tag);
    }
    @Test public void staleOnlyChecksTryEveryBackup(){
        Set<String> tried=ConcurrentHashMap.newKeySet();
        start(url->{
            tried.add(url.getHost());
            return new Reply(url,200,release("v1.5",digest));
        });
        assertThrows(IOException.class,()->routes.latest());
        assertEquals(new HashSet<>(HOSTS),tried);
    }
    @Test public void conflictingHashesFailClosed(){
        AtomicBoolean first=new AtomicBoolean(true);
        String other=digest.substring(0,digest.length()-1)+(digest.endsWith("0")?"1":"0");
        start(url->new Reply(url,200,release("v1.7",first.getAndSet(false)?other:digest)));
        assertThrows(IOException.class,()->routes.latest());
    }
    @Test public void rejectsRedirectsEvenWithValidBody(){
        start(url->new Reply(url,302,release("v1.7",digest)));
        assertThrows(IOException.class,()->routes.latest());
    }
    @Test public void onlyUploadedStableReleasesWithValidSizeAndDigest(){
        String data=new String(release("v1.7",digest),StandardCharsets.UTF_8);
        for(String invalid:new String[]{data.replace("false","true"),data.replace("v1.7","v1.7-beta"),
                data.replace("uploaded","new"),data.replace(digest,""),data.replace("196608","134217729"),
                data.replace("196608","-1"),"<html>unavailable</html>"}){
            start(url->new Reply(url,200,invalid.getBytes(StandardCharsets.UTF_8)));
            assertThrows(IOException.class,()->routes.latest());
            routes.cancel();
        }
    }
    @Test public void rejectsAssetFromDifferentRepository(){
        String text=new String(release("v1.7",digest),StandardCharsets.UTF_8);
        byte[] wrong=text.replace("Napart7/","other/").getBytes(StandardCharsets.UTF_8);
        start(url->new Reply(url,200,wrong));
        assertThrows(IOException.class,()->routes.latest());
    }
    @Test public void fallsBackToDownloadOnlyHostAfterTimeouts()throws Exception{
        Set<String> tried=ConcurrentHashMap.newKeySet();
        fetch(url->{
            tried.add(url.getHost());
            if(!url.getHost().equals("ghproxy.net"))throw new SocketTimeoutException();
            return new Reply(url,200,bytes);
        });
        assertTrue(tried.size()>1);
        assertArrayEquals(bytes,Files.readAllBytes(temp.toPath()));
    }
    @Test public void restartsAfterTruncation()throws Exception{
        AtomicBoolean first=new AtomicBoolean(true);
        fetch(url->{
            if(!first.getAndSet(false))return new Reply(url,200,bytes);
            return new Reply(url,200,bytes){
                @Override public InputStream getInputStream(){
                    return new ByteArrayInputStream(data,0,data.length/2);
                }
            };
        });
        assertFalse(first.get());
        assertArrayEquals(bytes,Files.readAllBytes(temp.toPath()));
    }
    @Test public void rejectsHtmlEvenWithMatchingHash()throws Exception{
        byte[] html=new byte[bytes.length];
        byte[] prefix="<html>".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(prefix,0,html,0,prefix.length);
        digest=checksum(html);
        assertThrows(IOException.class,()->fetch(url->new Reply(url,200,html)));
    }
    @Test public void rejectsTruncationAndCorruption()throws Exception{
        byte[] bad=bytes.clone();
        bad[bad.length-1]^=1;
        for(byte[] invalid:new byte[][]{Arrays.copyOf(bytes,bytes.length/2),bad}){
            assertThrows(IOException.class,()->fetch(url->new Reply(url,200,invalid)));
            routes.cancel();
        }
    }
    @Test public void rejectsDownloadRedirectEvenWithMatchingHash(){
        assertThrows(IOException.class,()->fetch(url->new Reply(url,302,bytes)));
    }
    @Test public void cancelDuringTransferDoesNotRetry()throws Exception{
        AtomicInteger downloads=new AtomicInteger();
        start(url->{
            if(LATEST.equals(url.getPath()))return new Reply(url,200,release("v1.7",digest));
            downloads.incrementAndGet();
            return new Reply(url,200,bytes);
        });
        UpdateRoutes.Release r=routes.latest();
        AtomicInteger atCancel=new AtomicInteger();
        assertThrows(InterruptedIOException.class,()->routes.download(r,temp,(message,percent)->{
            if(percent>=0){
                atCancel.set(downloads.get());
                routes.cancel();
            }
        }));
        assertTrue(atCancel.get()>0);
        assertEquals(atCancel.get(),downloads.get());
        assertTrue(temp.length()<bytes.length);
    }
    @Test public void cancellationDisconnectsPendingRequests()throws Exception{
        CountDownLatch pending=new CountDownLatch(1),disconnected=new CountDownLatch(1);
        start(url->new Reply(url,200,release("v1.7",digest)){
            @Override public int getResponseCode()throws IOException{
                pending.countDown();
                await(disconnected);
                return super.getResponseCode();
            }
            @Override public void disconnect(){disconnected.countDown();}
        });
        FutureTask<UpdateRoutes.Release> work=new FutureTask<>(()->routes.latest());
        new Thread(work).start();
        await(pending);
        routes.cancel();
        assertTrue(disconnected.await(2,TimeUnit.SECONDS));
        assertThrows(ExecutionException.class,()->work.get(2,TimeUnit.SECONDS));
    }
}
