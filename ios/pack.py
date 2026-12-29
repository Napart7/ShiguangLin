"""Build an unsigned arm64 iPhone IPA suitable for personal signing."""
from prepare import ROOT,SITE,prepare
from pathlib import Path
from zipfile import ZipFile,ZIP_DEFLATED
from PIL import Image
import plistlib,shutil,sys,subprocess,hashlib,tempfile

FRAMEWORKS={
    'UIKit': ('UIResponder UIWindow UIScreen UIViewController UIApplication UIActivityViewController','_UIApplicationMain'),
    'Foundation': ('NSString NSData NSBundle NSOperationQueue NSDictionary NSArray NSURL','_NSHomeDirectory _NSTemporaryDirectory ___CFConstantStringClassReference'),
    'WebKit': ('WKUserScript WKWebView WKWebViewConfiguration',''),
    'AVFoundation': ('AVAudioSession',''),
    'UserNotifications': ('UNNotificationSound UNUserNotificationCenter UNMutableNotificationContent UNTimeIntervalNotificationTrigger UNNotificationRequest','')
}
def cross(directory,out):
    # Only import declarations are generated here. The frameworks come from iOS.
    zig,linker=sys.argv[1:3]
    obj=directory/'App.o'
    subprocess.run([zig,'cc','-target','aarch64-ios.16.0','-Os','-fobjc-arc','-fblocks','-c',str(ROOT/'ios/App.m'),'-o',str(obj)],check=True)
    deps=[]
    def stub(name,path,symbols):
        tbd=directory/(name+'.tbd')
        tbd.write_text('--- !tapi-tbd-v3\narchs: [ arm64 ]\nplatform: ios\ninstall-name: '+path+
                       '\nexports:\n  - archs: [ arm64 ]\n    symbols: [ '+', '.join("'"+x+"'" for x in symbols)+' ]\n...\n',encoding='ascii')
        deps.append(str(tbd))
    stub('System','/usr/lib/libSystem.B.dylib','dyld_stub_binder ___stack_chk_fail ___stack_chk_guard __NSConcreteStackBlock __NSConcreteGlobalBlock __Block_object_assign __Block_object_dispose _memcpy _memset'.split())
    stub('objc','/usr/lib/libobjc.A.dylib',('_OBJC_METACLASS_$_NSObject __objc_empty_cache _objc_autoreleasePoolPush _objc_autoreleasePoolPop _objc_storeStrong _objc_msgSend _objc_release _objc_retain _objc_alloc _objc_alloc_init _objc_opt_new _objc_opt_class _objc_opt_isKindOfClass _objc_retainAutoreleaseReturnValue _objc_retainAutoreleasedReturnValue _objc_unsafeClaimAutoreleasedReturnValue _objc_setProperty_nonatomic _objc_retainBlock _objc_autoreleaseReturnValue _objc_getProperty _objc_setProperty_atomic _objc_storeWeak _objc_claimAutoreleasedReturnValue _objc_retainAutorelease _objc_msgSendSuper2 _objc_opt_self _objc_opt_respondsToSelector _objc_autorelease ___objc_personality_v0').split())
    for name,(classes,functions) in FRAMEWORKS.items():
        symbols=functions.split()+['_OBJC_CLASS_$_'+c for c in classes.split()]
        if name=='UIKit':symbols.append('_OBJC_METACLASS_$_UIResponder')
        stub(name,'/System/Library/Frameworks/'+name+'.framework/'+name,symbols)
    subprocess.run([linker,'-arch','arm64','-platform_version','ios','16.0','18.0','-pie','-headerpad','0x1000','-no_adhoc_codesign','-o',str(out),str(obj),*deps],check=True)

def build(directory):
    app=directory/'Payload/ShiguangLin.app'
    app.mkdir(parents=True)
    out=app/'ShiguangLin'
    if len(sys.argv)==3:cross(directory,out)
    else:
        subprocess.run(['xcrun','--sdk','iphoneos','clang','-target','arm64-apple-ios16.0','-Os','-fobjc-arc','-fblocks',
            str(ROOT/'ios/App.m'),'-o',str(out),*[x for fw in FRAMEWORKS for x in ('-framework',fw)]],check=True)
    prepare()
    web=app/'web'
    shutil.copytree(SITE,web,ignore=shutil.ignore_patterns('sw.js','files.json','app.webmanifest','.nojekyll'))
    html=web/'index.html'
    source=html.read_text(encoding='utf8').replace('<link rel="manifest" href="app.webmanifest">','')
    html.write_text(source.replace("'self'", "'self' file:"),encoding='utf8')
    icon=Image.open(web/'art/icon512.png')
    icon.resize((60,60),Image.Resampling.LANCZOS).save(app/'Icon60.png')
    for scale in (2,3):
        icon.resize((60*scale,)*2,Image.Resampling.LANCZOS).save(app/f'Icon60@{scale}x.png')
    info=dict(CFBundleDevelopmentRegion='zh_CN',CFBundleDisplayName='时光林',CFBundleExecutable='ShiguangLin',
      CFBundleIdentifier='app.shiguanglin.ios',CFBundleName='ShiguangLin',CFBundlePackageType='APPL',
      CFBundleInfoDictionaryVersion='6.0',CFBundleShortVersionString='1.7.1',CFBundleVersion='2',
      CFBundleSupportedPlatforms=['iPhoneOS'],MinimumOSVersion='16.0',UIDeviceFamily=[1],
      UIRequiredDeviceCapabilities=['arm64'],LSRequiresIPhoneOS=True,UILaunchScreen={},
      UIBackgroundModes=['audio','remote-notification'],
      UISupportedInterfaceOrientations=['UIInterfaceOrientation'+d for d in ('Portrait','LandscapeLeft','LandscapeRight')],
      UIUserInterfaceStyle='Light',CFBundleIconFiles=['Icon60'],
      CFBundleIcons={'CFBundlePrimaryIcon':{'CFBundleIconFiles':['Icon60']}})
    (app/'Info.plist').write_bytes(plistlib.dumps(info))
    (ROOT/'dist').mkdir(exist_ok=True)
    package=ROOT/'dist/ShiguangLin-iPhone-1.7.1-Unsigned.ipa'
    with ZipFile(package,'w',ZIP_DEFLATED) as archive:
        for f in sorted(app.rglob('*')):
            if f.is_file():
                archive.write(f,f.relative_to(directory).as_posix())
                member=archive.filelist[-1]
                member.create_system=3
                member.external_attr=(0o100755 if f==out else 0o100644)<<16
    with ZipFile(package) as z:assert z.testzip() is None
    print(package,package.stat().st_size,hashlib.sha256(package.read_bytes()).hexdigest())

if __name__=='__main__':
    (ROOT/'build').mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT/'build') as work:build(Path(work))
