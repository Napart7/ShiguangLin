package app.shiguanglin.local;

import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;

/** One explicit release check. No startup requests, account or telemetry. */
final class UpdateCheck {
    private final UpdateRoutes routes;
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
        routes=new UpdateRoutes(current,url->(HttpsURLConnection)url.openConnection());
    }
    void cancel(){routes.cancel();}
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
    String run(Progress progress)throws Exception{
        UpdateRoutes.Release release=routes.latest();
        String tag=release.tag;
        if(ReleaseVersion.compare(tag,current)<=0)return null;
        long size=release.size;
        if(app.getCacheDir().getUsableSpace()<2*size)throw new Problem("手机可用空间不足");
        File temp=File.createTempFile("update-", ".part",app.getCacheDir());
        try{
            routes.download(release,temp,progress);
            routes.checkCancelled();
            progress.show("正在核对安装包和签名",-1);
            verify(temp,tag);
            routes.checkCancelled();
            if(!temp.renameTo(UpdateProvider.file(app)))throw new IOException();
            return tag;
        }finally{temp.delete();}
    }
}
