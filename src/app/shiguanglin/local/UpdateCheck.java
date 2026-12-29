package app.shiguanglin.local;

import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;

/** One explicit release check. No startup requests, account or telemetry. */
final class UpdateCheck {
    private static final String LATEST="https://api.github.com/repos/Napart7/ShiguangLin/releases/latest";
    private static final String RELEASE="https://github.com/Napart7/ShiguangLin/releases/download/";
    private static final int MAX_BYTES=128*1024*1024;
    private volatile boolean cancelled;
    private final Context app;
    private final PackageInfo installed;
    final String current;
    interface Progress {void show(String message,int percent);}
    static final class Problem extends IOException {Problem(String msg){super(msg);}}
    UpdateCheck(Context c){
        app=c.getApplicationContext();
        try{installed=app.getPackageManager().getPackageInfo(app.getPackageName(),flags());}
        catch(PackageManager.NameNotFoundException e){throw new IllegalStateException(e);}
        current=installed.versionName;
    }
    void cancel(){cancelled=true;}
    private void checkCancelled()throws InterruptedIOException{
        if(cancelled)throw new InterruptedIOException();
    }
    private HttpsURLConnection open(String url)throws IOException{
        URL next=new URL(url);
        for(int i=0;i<6;i++){
            checkCancelled();
            String host=next.getHost();
            if(!"https".equals(next.getProtocol()) || next.getUserInfo()!=null ||
               !(host.equals("api.github.com") || host.equals("github.com") ||
                 host.endsWith(".githubusercontent.com")))throw new Problem("更新地址不受信任，已停止下载");
            HttpsURLConnection conn=(HttpsURLConnection)next.openConnection();
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(13000);
            conn.setReadTimeout(24000);
            conn.setRequestProperty("User-Agent","ShiguangLin/"+current);
            conn.setRequestProperty("Accept-Encoding","identity");
            boolean keep=false;
            try{
                int status=conn.getResponseCode();
                if(status==200){keep=true;return conn;}
                if(status==403 || status==429)throw new Problem("更新服务暂时受限，请稍后重试");
                String location=conn.getHeaderField("Location");
                if(status<300 || status>=400 || location==null)
                    throw new Problem("更新服务暂时不可用，请稍后再试");
                next=new URL(next,location);
            }finally{if(!keep)conn.disconnect();}
        }
        throw new Problem("更新地址异常，请稍后重试");
    }
    private JSONObject latest()throws Exception{
        HttpsURLConnection conn=open(LATEST);
        try(InputStream in=conn.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] chunk=new byte[8192];
            for(int n;(n=in.read(chunk))!=-1;){
                checkCancelled();
                if(data.size()+n>1024*1024)throw new Problem("版本信息异常");
                data.write(chunk,0,n);
            }
            return new JSONObject(data.toString("UTF-8"));
        }finally{conn.disconnect();}
    }
    private static int flags(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    private static Signature[] signers(PackageInfo p){
        if(Build.VERSION.SDK_INT>=28)return p.signingInfo==null?null:p.signingInfo.getApkContentsSigners();
        return p.signatures;
    }
    private static long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    private void verify(File file,String tag)throws Problem{
        PackageInfo candidate=app.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(),flags());
        if(candidate==null || !app.getPackageName().equals(candidate.packageName) ||
           !ReleaseVersion.valid(candidate.versionName) || ReleaseVersion.compare(tag,candidate.versionName)!=0 ||
           code(candidate)<=code(installed))throw new Problem("安装包或版本不匹配，已取消安装");
        Signature[] trusted=signers(installed);
        if(trusted==null || trusted.length==0 || !Arrays.equals(trusted,signers(candidate)))
            throw new Problem("安装包签名与当前版本不符，已取消安装");
        if(candidate.applicationInfo==null || candidate.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)
            throw new Problem("新版需要更高版本的 Android");
    }
    private static String hex(byte[] bytes){
        StringBuilder b=new StringBuilder();
        for(byte v:bytes)b.append(Integer.toHexString(256+(v&255)).substring(1));
        return b.toString();
    }
    private void download(String url,File temp,long size,String digest,String tag,Progress progress)throws Exception{
        HttpsURLConnection conn=open(url);
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        long count=0;
        try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
            byte[] bytes=new byte[65536];
            int shown=-1;
            for(int n;(n=in.read(bytes))!=-1;){
                checkCancelled();
                count+=n;
                if(count>size)throw new Problem("安装包大小异常，已停止下载");
                out.write(bytes,0,n);hash.update(bytes,0,n);
                int pct=(int)(100*count/size);
                if(pct!=shown){
                    shown=pct;
                    progress.show("正在下载 "+tag+"  ·  "+pct+"%",pct);
                }
            }
        }finally{conn.disconnect();}
        if(count!=size || !("sha256:"+hex(hash.digest())).equalsIgnoreCase(digest))
            throw new Problem("安装包完整性校验失败，请重新下载");
    }
    String run(Progress progress)throws Exception{
        JSONObject release=latest();
        String tag=release.getString("tag_name");
        if(release.optBoolean("draft") || release.optBoolean("prerelease") || !ReleaseVersion.valid(tag))
            throw new Problem("未找到可安装的正式版");
        if(ReleaseVersion.compare(tag,current)<=0)return null;
        JSONObject asset=null;
        JSONArray files=release.getJSONArray("assets");
        for(int i=0;i<files.length();i++){
            JSONObject f=files.getJSONObject(i);
            if(ReleaseVersion.apk(f.optString("name"),tag)){
                asset=f;
                if("ShiguangLin.apk".equals(f.optString("name")))break;
            }
        }
        if(asset==null)throw new Problem("新版安装包尚未发布，请稍后再试");
        String url=RELEASE+tag+"/"+asset.getString("name");
        String digest=asset.optString("digest","");
        long size=asset.getLong("size");
        if(!url.equals(asset.getString("browser_download_url")) || size<1 || size>MAX_BYTES ||
                !digest.matches("sha256:[a-fA-F0-9]{64}"))throw new Problem("无法验证新版安装包来源，请稍后再试");
        if(app.getCacheDir().getUsableSpace()<2*size)throw new Problem("手机可用空间不足");
        File temp=File.createTempFile("update-", ".part",app.getCacheDir());
        try{
            download(url,temp,size,digest,tag,progress);
            checkCancelled();
            progress.show("正在核对安装包和签名",-1);
            verify(temp,tag);
            checkCancelled();
            if(!temp.renameTo(UpdateProvider.file(app)))throw new IOException();
            return tag;
        }finally{temp.delete();}
    }
}
