package app.shiguanglin.local;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowSigningInfo;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE, sdk=35)
public class UpdateCheckTest {
    private Context context;
    private ShadowPackageManager packages;
    private File candidate;
    private UpdateCheck updater;

    private PackageInfo info(String version,int code,int minSdk,int signature){
        PackageInfo p=new PackageInfo();
        p.packageName=context.getPackageName();
        p.versionName=version;
        p.setLongVersionCode(code);
        p.applicationInfo=new ApplicationInfo(context.getApplicationInfo());
        p.applicationInfo.minSdkVersion=minSdk;
        p.signingInfo=new SigningInfo();
        ShadowSigningInfo signing=Shadow.extract(p.signingInfo);
        signing.setSignatures(new Signature[]{new Signature(new byte[]{(byte)signature})});
        return p;
    }
    @Before public void prepare()throws Exception{
        context=RuntimeEnvironment.getApplication();
        packages=Shadow.extract(context.getPackageManager());
        packages.installPackage(info("1.5",7,26,1));
        updater=new UpdateCheck(context);
        assertEquals("1.5",updater.current);
        candidate=File.createTempFile("candidate-", ".part",context.getCacheDir());
    }
    private void verify(PackageInfo p)throws Exception{
        packages.setPackageArchiveInfo(candidate.getAbsolutePath(),p);
        Method method=UpdateCheck.class.getDeclaredMethod("verify",File.class,String.class);
        method.setAccessible(true);
        try{method.invoke(updater,candidate,"v1.6");}
        catch(InvocationTargetException e){throw (Exception)e.getCause();}
    }
    @Test public void onlyCompatibleSignedUpgrade()throws Exception{
        verify(info("1.6",8,35,1));
        PackageInfo other=info("1.6",8,26,1);
        other.packageName="example.different";
        PackageInfo unsigned=info("1.6",8,26,1);
        unsigned.signingInfo=null;
        for(PackageInfo bad:new PackageInfo[]{other,unsigned,info("1.7",8,26,1),
                info("1.6",7,26,1),info("1.6",6,26,1),info("1.6",8,36,1),info("1.6",8,26,2)}){
            assertThrows(UpdateCheck.Problem.class,()->verify(bad));
        }
    }
    @Test public void onlyInstallerCacheCanBeRead()throws Exception{
        Uri uri=UpdateProvider.uri(context);
        UpdateProvider provider=Robolectric.buildContentProvider(UpdateProvider.class)
            .create(uri.getAuthority()).get();
        File apk=UpdateProvider.file(context);
        try(FileOutputStream out=new FileOutputStream(apk)){out.write(new byte[]{1,2,3});}
        try(ParcelFileDescriptor fd=provider.openFile(uri,"r")){
            assertEquals(3,fd.getStatSize());
            assertEquals(UpdateProvider.TYPE,provider.getType(uri));
        }
        for(String mode:new String[]{"w","rw","wt","wa"})
            assertThrows(java.io.FileNotFoundException.class,()->provider.openFile(uri,mode));
        assertThrows(IllegalArgumentException.class,()->provider.openFile(Uri.withAppendedPath(uri,"extra"),"r"));
        assertThrows(IllegalArgumentException.class,()->provider.openFile(uri.buildUpon().path("/other.apk").build(),"r"));
        assertThrows(UnsupportedOperationException.class,()->provider.delete(uri,null,null));
        assertEquals(3,apk.length());
    }
}
