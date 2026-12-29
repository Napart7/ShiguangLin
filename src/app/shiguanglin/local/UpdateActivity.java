package app.shiguanglin.local;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** Checking starts only when the user taps the settings row. */
public final class UpdateActivity extends Kit {
    private static final int ACCESS=41, INSTALL=42;
    private TextView status,action;
    private ProgressBar bar;
    private boolean resumed;
    private Job job;

    private static final class Job {
        final UpdateCheck check;
        final Handler main=new Handler(Looper.getMainLooper());
        UpdateActivity owner;
        String message="正在通过多条线路检查新版",tag;
        int progress=-1;
        boolean done,launch,waiting,retry;
        Job(Context c){check=new UpdateCheck(c);}
        void show(String message,int progress){
            this.message=message;this.progress=progress;
            if(owner!=null)owner.paint();
        }
        void start(){
            new Thread(()->{
                try{
                    String found=check.run((text,percent)->main.post(()->show(text,percent)));
                    main.post(()->{
                        tag=found;done=true;launch=tag!=null;
                        show(launch?"已验证 "+tag+"，准备安装":"当前已是最新版本",100);
                    });
                }catch(Exception error){
                    main.post(()->{
                        done=true;retry=true;
                        show(error instanceof UpdateCheck.Problem?error.getMessage():
                            "暂时无法完成更新，请检查网络和存储空间后重试",0);
                    });
                }
            },"ReleaseCheck").start();
        }
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);initRoot(false);
        body=box(true);pad(body,22,8);
        scroll=new ScrollView(this);scroll.addView(body);add(root,scroll,width()>540?540:MATCH,MATCH);
        LinearLayout header=box(false);
        add(header,iconBtn("left","返回设置",GREEN,WHITE,this::finish),44,44);
        gap(header,12);weight(header,txt("检查软件更新",23,INK,true),WRAP);
        add(body,header,MATCH,64);
        gap(body,26);
        LinearLayout panel=card(22);
        add(panel,icon("sprout",GREEN),40,40);gap(panel,10);
        job=(Job)getLastNonConfigurationInstance();
        if(job==null){job=new Job(this);job.start();}
        job.owner=this;
        add(panel,center("时光林  "+job.check.current,18,INK,true),MATCH,38);
        gap(panel,12);
        status=center("",16,INK,true);add(panel,status,MATCH,WRAP);
        gap(panel,16);bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        add(panel,bar,MATCH,10);gap(panel,12);
        add(panel,txt("通过第三方中转站检查并自动下载新版，线路慢或中断时自动切换。核对安装包和签名后，由你在 Android 系统窗口确认更新。",14,GREY,false),MATCH,WRAP);
        gap(body,20);
        action=button("",true,this::act);add(body,action,MATCH,52);gap(body,16);
        paint();
    }
    private void act(){
        if(!job.done || !job.retry && job.tag==null){finish();return;}
        if(job.retry){
            job.owner=null;job=new Job(this);job.owner=this;paint();job.start();return;
        }
        job.launch=true;paint();
    }
    private void paint(){
        status.setText(job.message);
        bar.setVisibility(job.done?View.GONE:View.VISIBLE);
        bar.setIndeterminate(job.progress<0);
        if(job.progress>=0)bar.setProgress(job.progress);
        action.setText(!job.done?"取消":job.retry?"重新检查":job.tag!=null?"继续安装":"返回设置");
        action.setEnabled(!job.waiting);
        if(resumed && job.launch && !job.waiting && !isFinishing()){
            job.launch=false;
            install();
        }
    }
    private void install(){
        if(!UpdateProvider.file(this).isFile()){
            job.retry=true;job.show("安装包已过期，请重新检查",0);return;
        }
        try{
            job.waiting=true;
            if(!getPackageManager().canRequestPackageInstalls()){
                job.show("请允许时光林安装应用，返回后将自动继续",100);
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+getPackageName())),ACCESS);
                return;
            }
            job.show("已验证 "+job.tag+"，请在系统窗口确认安装",100);
            Intent intent=new Intent(Intent.ACTION_INSTALL_PACKAGE,UpdateProvider.uri(this))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(Intent.EXTRA_RETURN_RESULT,true);
            startActivityForResult(intent,INSTALL);
        }catch(ActivityNotFoundException|SecurityException e){
            job.waiting=false;
            job.show("系统未允许安装，请在设置中检查安装权限",100);
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        job.waiting=false;
        if(request==ACCESS){
            job.launch=getPackageManager().canRequestPackageInstalls();
            job.show(job.launch?"准备安装 "+job.tag:"未允许安装，可稍后继续",100);
        }else if(request==INSTALL){
            revokeUriPermission(UpdateProvider.uri(this),Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if(result==Activity.RESULT_OK){UpdateProvider.file(this).delete();finish();}
            else job.show("安装未完成，当前版本仍可正常使用",100);
        }
    }
    @Override public Object onRetainNonConfigurationInstance(){return job;}
    @Override protected void onResume(){super.onResume();resumed=true;paint();}
    @Override protected void onPause(){resumed=false;super.onPause();}
    @Override public void finish(){
        if(job!=null && !job.done)job.check.cancel();
        super.finish();
    }
    @Override protected void onDestroy(){
        if(job!=null && job.owner==this){
            job.owner=null;
            if(!isChangingConfigurations() && !isFinishing() && !job.done)job.check.cancel();
        }
        super.onDestroy();
    }
}
