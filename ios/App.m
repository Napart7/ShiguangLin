#if __has_include(<UIKit/UIKit.h>)
#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>
#import <AVFoundation/AVFoundation.h>
#import <UserNotifications/UserNotifications.h>
#else
#import "PublicAPI.h"
#endif

@interface GroveApp : UIResponder <UIApplicationDelegate, WKScriptMessageHandler, WKNavigationDelegate>
@property(strong, nonatomic) UIWindow *window;
@property(strong, nonatomic) WKWebView *web;
@property(strong, nonatomic) NSURL *entry;
@property(strong, nonatomic) NSString *store;
@end

@implementation GroveApp
- (BOOL)application:(UIApplication *)application didFinishLaunchingWithOptions:(NSDictionary *)options {
    self.window = [[UIWindow alloc] initWithFrame:UIScreen.mainScreen.bounds];
    self.window.overrideUserInterfaceStyle = 1;
    UIViewController *root = [UIViewController new];
    self.window.rootViewController = root;
    self.store = [NSHomeDirectory() stringByAppendingPathComponent:@"Library/Forest.json"];
    [self configureAudioSession];
    WKWebViewConfiguration *config = [WKWebViewConfiguration new];
    config.allowsInlineMediaPlayback = YES;
    config.mediaTypesRequiringUserActionForPlayback = 0;
    [config.userContentController addScriptMessageHandler:self name:@"grove"];
    self.web = [[WKWebView alloc] initWithFrame:self.window.bounds configuration:config];
    self.web.navigationDelegate = self;
    [self refreshSnapshot];
    self.web.scrollView.contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentNever;
    root.view = self.web;
    NSURL *directory = [NSBundle.mainBundle.resourceURL URLByAppendingPathComponent:@"web" isDirectory:YES];
    self.entry = [directory URLByAppendingPathComponent:@"index.html"];
    [self.web loadFileURL:self.entry allowingReadAccessToURL:directory];
    [self.window makeKeyAndVisible];
    return YES;
}

- (void)configureAudioSession {
    AVAudioSession *session = [AVAudioSession sharedInstance];
    [session setCategory:AVAudioSessionCategoryPlayback
                    mode:AVAudioSessionModeDefault
                 options:AVAudioSessionCategoryOptionMixWithOthers
                   error:NULL];
    [session setActive:YES error:NULL];
}

- (void)webView:(WKWebView *)web decidePolicyForNavigationAction:(WKNavigationAction *)action
 decisionHandler:(void (^)(WKNavigationActionPolicy))decide {
    NSURL *url = action.request.URL;
    decide([self.entry isEqual:url] ? WKNavigationActionPolicyAllow : WKNavigationActionPolicyCancel);
}

- (void)webViewWebContentProcessDidTerminate:(WKWebView *)web {
    [self refreshSnapshot];
    [web loadFileURL:self.entry allowingReadAccessToURL:self.entry.URLByDeletingLastPathComponent];
}
- (void)refreshSnapshot {
    WKUserContentController *controller = self.web.configuration.userContentController;
    [controller removeAllUserScripts];
    NSData *saved = [NSData dataWithContentsOfFile:self.store];
    if (saved) {
        NSString *js = [NSString stringWithFormat:@"window.groveSnapshot='%@';",
                         [saved base64EncodedStringWithOptions:0]];
        [controller addUserScript:[[WKUserScript alloc] initWithSource:js
            injectionTime:WKUserScriptInjectionTimeAtDocumentStart forMainFrameOnly:YES]];
    }
}

- (void)userContentController:(WKUserContentController *)controller didReceiveScriptMessage:(WKScriptMessage *)message {
    if (!message.frameInfo.isMainFrame || ![self.entry isEqual:message.webView.URL] ||
        ![message.body isKindOfClass:[NSDictionary class]]) return;
    NSDictionary *body = message.body;
    NSString *action = [body objectForKey:@"action"];
    NSString *value = [body objectForKey:@"value"];
    if (![action isKindOfClass:[NSString class]] || ![value isKindOfClass:[NSString class]]) return;
    if ([action isEqualToString:@"save"]) {
        if (![value writeToFile:self.store atomically:YES encoding:NSUTF8StringEncoding error:NULL])
            [self.web evaluateJavaScript:@"window.saveFailed()" completionHandler:nil];
    } else if ([action isEqualToString:@"awake"]) {
        UIApplication.sharedApplication.idleTimerDisabled = [value isEqualToString:@"on"];
    } else if ([action isEqualToString:@"permission"]) {
        [UNUserNotificationCenter.currentNotificationCenter requestAuthorizationWithOptions:
            UNAuthorizationOptionAlert | UNAuthorizationOptionSound completionHandler:^(BOOL granted, NSError *error) {
                [[NSOperationQueue mainQueue] addOperationWithBlock:^{
                    [self.web evaluateJavaScript:granted ? @"window.authorized(true)" : @"window.authorized(false)" completionHandler:nil];
                }];
            }];
    } else if ([action isEqualToString:@"alarm"]) {
        UNUserNotificationCenter *center = UNUserNotificationCenter.currentNotificationCenter;
        [center removeAllPendingNotificationRequests];
        double delay = value.doubleValue;
        if (delay > 0 && delay <= 86400) {
            UNMutableNotificationContent *content = [UNMutableNotificationContent new];
            content.title = @"时光林";
            content.body = [[body objectForKey:@"rest"] isEqual:@"yes"] ? @"休息结束，准备开始下一次专注吧。" : @"专注完成，回林地看看新种的树吧。";
            content.sound = UNNotificationSound.defaultSound;
            UNTimeIntervalNotificationTrigger *trigger = [UNTimeIntervalNotificationTrigger triggerWithTimeInterval:
                delay < 1 ? 1 : delay repeats:NO];
            [center addNotificationRequest:[UNNotificationRequest requestWithIdentifier:@"forest.timer"
                content:content trigger:trigger] withCompletionHandler:nil];
        }
    } else if ([action isEqualToString:@"export"] && [value hasPrefix:@"GROVE-1\n"]) {
        NSString *file = [NSTemporaryDirectory() stringByAppendingPathComponent:@"ShiguangLin.txt"];
        if (![value writeToFile:file atomically:YES encoding:NSUTF8StringEncoding error:NULL]) {
            [self.web evaluateJavaScript:@"window.saveFailed()" completionHandler:nil];
            return;
        }
        NSArray *items = [NSArray arrayWithObject:[NSURL fileURLWithPath:file]];
        UIActivityViewController *share = [[UIActivityViewController alloc] initWithActivityItems:items applicationActivities:nil];
        share.popoverPresentationController.sourceView = self.web;
        share.popoverPresentationController.sourceRect = self.web.bounds;
        [self.window.rootViewController presentViewController:share animated:YES completion:nil];
    } else if ([action isEqualToString:@"open"] &&
        ([value hasPrefix:@"https://github.com/Napart7/ShiguangLin/issues"] ||
         [value hasPrefix:@"https://napart7.github.io/ShiguangLin/"])) {
        NSURL *url = [NSURL URLWithString:value];
        if (url) [UIApplication.sharedApplication openURL:url options:[NSDictionary dictionary] completionHandler:nil];
    }
}
@end

int main(int argc, char *argv[]) {
    @autoreleasepool { return UIApplicationMain(argc,argv,nil,@"GroveApp"); }
}
