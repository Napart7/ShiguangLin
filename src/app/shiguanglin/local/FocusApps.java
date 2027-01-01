package app.shiguanglin.local;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.telecom.TelecomManager;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Session-local classification. No installed-app list or history is written to disk. */
final class FocusApps {
    private final Context context;
    private final PackageManager pm;
    private final Set<String> protectedPackages=new HashSet<>(),protectedPages=new HashSet<>();
    private final Set<String> launchable=new HashSet<>(),entryPages=new HashSet<>();
    private boolean ready,indexed;
    boolean limited;
    FocusApps(Context context){this.context=context;pm=context.getPackageManager();}

    static String page(String pkg,String name){
        if(name==null)return "";
        if(!name.isEmpty() && name.indexOf('.')<0)return pkg+"."+name;
        return name.startsWith(".")?pkg+name:name;
    }
    private void protect(ResolveInfo info){
        ActivityInfo activity=info.activityInfo;
        if(activity==null || activity.packageName==null)return;
        String pkg=activity.packageName;
        ApplicationInfo app=activity.applicationInfo;
        if(app!=null && (app.flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)
            protectedPackages.add(pkg);
        protectedPages.add(pkg+"/"+page(pkg,activity.name));
        if(activity.targetActivity!=null)protectedPages.add(pkg+"/"+page(pkg,activity.targetActivity));
        protectedPages.add(pkg+"/");
    }
    void invalidateRoles(){protectedPackages.clear();protectedPages.clear();ready=false;}
    private void protectSystem(){
        Collections.addAll(protectedPackages,context.getPackageName(),"android",
            "com.android.permissioncontroller","com.google.android.permissioncontroller",
            "com.android.systemui","com.android.settings","com.android.emergency",
            "com.android.packageinstaller","com.google.android.packageinstaller",
            "com.android.incallui","com.google.android.dialer","com.android.dialer",
            "com.android.documentsui","com.google.android.documentsui",
            "com.android.phone","com.android.server.telecom",
            "com.vivo.permissionmanager","com.iqoo.secure","com.vivo.settings","com.vivo.incallui");
        // A vendor can restrict one role lookup while every other package
        // is visible. Never treat such a failure as an empty allowlist check.
        protectHandlers(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),true);
        protectHandlers(new Intent(Settings.ACTION_SETTINGS),false);
        String phone=null;
        try{
            TelecomManager calls=context.getSystemService(TelecomManager.class);
            if(calls!=null)phone=calls.getDefaultDialerPackage();
        }catch(RuntimeException unavailable){limited=true;}
        if(phone!=null && !phone.isEmpty())protectedPackages.add(phone);
        else{
            // Some devices expose no TelecomManager. Keep the system and
            // resolved phone handlers reachable even when this role is hidden.
            protectHandlers(new Intent(Intent.ACTION_DIAL),true);
            protectHandlers(new Intent(Intent.ACTION_DIAL,android.net.Uri.parse("tel:")),true);
        }
        ready=true;
    }
    private void protectHandlers(Intent intent,boolean exemptDefault){
        if(exemptDefault)try{
            ResolveInfo primary=pm.resolveActivity(intent,PackageManager.MATCH_DEFAULT_ONLY);
            if(primary!=null && primary.activityInfo!=null)protectedPackages.add(primary.activityInfo.packageName);
        }catch(RuntimeException unavailable){limited=true;}
        try{
            for(ResolveInfo handler:pm.queryIntentActivities(intent,0))protect(handler);
        }catch(RuntimeException unavailable){limited=true;}
    }
    // Some builds restrict package lookups once the caller is in the background.
    // Use the same public launcher query as the picker while the timer starts.
    void prepare(boolean inApp){
        // Preload roles on a confirmed return. On a cold restore the default
        // launcher may still be changing, so resolve it at first classification.
        if(inApp && !ready)protectSystem();
        if(indexed)return;
        indexed=true;
        try{
            Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for(ResolveInfo info:pm.queryIntentActivities(i,0)){
                ActivityInfo a=info.activityInfo;
                if(a==null || !a.exported || a.packageName==null || a.packageName.equals(context.getPackageName()))continue;
                launchable.add(a.packageName);
                entryPages.add(a.packageName+"/"+page(a.packageName,a.name));
                if(a.targetActivity!=null)entryPages.add(a.packageName+"/"+page(a.packageName,a.targetActivity));
            }
            limited|=launchable.isEmpty();
        }catch(RuntimeException restricted){limited=true;}
    }
    boolean ordinary(String pkg,String name){
        if(pkg==null || pkg.equals(context.getPackageName()))return false;
        prepare(true);
        if(protectedPackages.contains(pkg) || protectedPages.contains(pkg+"/"+page(pkg,name)))return false;
        if(launchable.contains(pkg))return true;
        try{return pm.getLaunchIntentForPackage(pkg)!=null;}
        catch(RuntimeException restricted){limited=true;return false;}
    }
    // Ignore toasts, input methods, dialogs and other non-activity window events.
    boolean activity(String pkg,String name){
        if(pkg==null || name==null || name.isEmpty())return false;
        prepare(true);
        String canonical=page(pkg,name);
        if(entryPages.contains(pkg+"/"+canonical))return true;
        // Vendor settings and dialers can use private activities which are
        // not resolvable outside their package. Always yield to those pages.
        if(protectedPackages.contains(pkg) && canonical.startsWith(pkg+"."))return true;
        try{
            ActivityInfo a=pm.getActivityInfo(new ComponentName(pkg,canonical),0);
            return pkg.equals(a.packageName) && a.enabled;
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return false;}
    }
}
