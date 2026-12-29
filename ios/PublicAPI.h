// Declarations of the public system interfaces used by App.m for a cross build.
// Apple SDK builds use the full framework headers instead.
#define nil ((id)0)
#define NULL ((void *)0)
#define YES ((BOOL)1)
#define NO ((BOOL)0)
typedef _Bool BOOL;
typedef unsigned long NSUInteger;
typedef long NSInteger;
typedef struct CGPoint {double x,y;} CGPoint;
typedef struct CGSize {double width,height;} CGSize;
typedef struct CGRect {CGPoint origin; CGSize size;} CGRect;
typedef NSInteger WKNavigationActionPolicy;
enum {NSUTF8StringEncoding=4, WKUserScriptInjectionTimeAtDocumentStart=0,
    WKNavigationActionPolicyAllow=1, WKNavigationActionPolicyCancel=0,
    UNAuthorizationOptionAlert=4, UNAuthorizationOptionSound=2,
    UIScrollViewContentInsetAdjustmentNever=2};
@protocol UIApplicationDelegate @end
@protocol WKScriptMessageHandler @end
@protocol WKNavigationDelegate @end
@class NSError, NSString, NSURL;
#define AVAudioSessionCategoryPlayback @"AVAudioSessionCategoryPlayback"
#define AVAudioSessionModeDefault @"AVAudioSessionModeDefault"
enum { AVAudioSessionCategoryOptionMixWithOthers = 1 << 0 };
__attribute__((objc_root_class))
@interface NSObject
+ (instancetype)alloc;
+ (instancetype)new;
+ (Class)class;
- (BOOL)isEqual:(id)obj;
- (BOOL)isKindOfClass:(Class)type;
@end
@interface NSString : NSObject
+ (instancetype)stringWithFormat:(NSString *)format,...;
- (NSString *)stringByAppendingPathComponent:(NSString *)s;
- (BOOL)isEqualToString:(NSString *)s;
- (BOOL)hasPrefix:(NSString *)s;
- (BOOL)writeToFile:(NSString *)path atomically:(BOOL)atomic encoding:(NSUInteger)encoding error:(NSError **)error;
@property(readonly) double doubleValue;
@end
@interface NSData : NSObject
+ (instancetype)dataWithContentsOfFile:(NSString *)file;
- (NSString *)base64EncodedStringWithOptions:(NSUInteger)options;
@end
@interface NSArray : NSObject
+ (instancetype)arrayWithObject:(id)obj;
@end
@interface NSDictionary : NSObject
+ (instancetype)dictionary;
- (id)objectForKey:(id)key;
@end
@interface NSURL : NSObject
+ (instancetype)fileURLWithPath:(NSString *)path;
+ (instancetype)URLWithString:(NSString *)s;
- (NSURL *)URLByAppendingPathComponent:(NSString *)s;
- (NSURL *)URLByAppendingPathComponent:(NSString *)s isDirectory:(BOOL)flag;
@property(readonly) NSURL *URLByDeletingLastPathComponent;
@end
@interface NSBundle : NSObject
+ (instancetype)mainBundle;
@property(readonly) NSURL *resourceURL;
@end
@interface NSOperationQueue : NSObject
+ (instancetype)mainQueue;
- (void)addOperationWithBlock:(void (^)(void))block;
@end
@interface UIResponder : NSObject @end
@interface UIApplication : UIResponder
+ (instancetype)sharedApplication;
@property BOOL idleTimerDisabled;
- (void)openURL:(NSURL *)url options:(NSDictionary *)opts completionHandler:(void (^)(BOOL))handler;
@end
@interface AVAudioSession : NSObject
+ (instancetype)sharedInstance;
- (BOOL)setCategory:(NSString *)category mode:(NSString *)mode options:(NSUInteger)options error:(NSError **)error;
- (BOOL)setActive:(BOOL)active error:(NSError **)error;
@end
@interface UIScreen : NSObject
+ (instancetype)mainScreen;
@property(readonly) CGRect bounds;
@end
@interface UIView : UIResponder
@property(readonly) CGRect bounds;
@property NSInteger overrideUserInterfaceStyle;
@end
@interface UIScrollView : UIView
@property NSInteger contentInsetAdjustmentBehavior;
@end
@interface UIPopoverPresentationController : NSObject
@property(strong) UIView *sourceView;
@property CGRect sourceRect;
@end
@interface UIViewController : UIResponder
@property(strong) UIView *view;
@property(readonly) UIPopoverPresentationController *popoverPresentationController;
- (void)presentViewController:(UIViewController *)vc animated:(BOOL)flag completion:(void (^)(void))handler;
@end
@interface UIActivityViewController : UIViewController
- (instancetype)initWithActivityItems:(NSArray *)items applicationActivities:(NSArray *)activities;
@end
@interface UIWindow : UIView
- (instancetype)initWithFrame:(CGRect)frame;
@property(strong) UIViewController *rootViewController;
- (void)makeKeyAndVisible;
@end
@interface WKUserScript : NSObject
- (instancetype)initWithSource:(NSString *)src injectionTime:(NSInteger)at forMainFrameOnly:(BOOL)flag;
@end
@interface WKUserContentController : NSObject
- (void)addScriptMessageHandler:(id)obj name:(NSString *)name;
- (void)addUserScript:(WKUserScript *)script;
- (void)removeAllUserScripts;
@end
@interface WKWebViewConfiguration : NSObject
@property BOOL allowsInlineMediaPlayback;
@property NSUInteger mediaTypesRequiringUserActionForPlayback;
@property(readonly) WKUserContentController *userContentController;
@end
@interface WKWebView : UIView
- (instancetype)initWithFrame:(CGRect)frame configuration:(WKWebViewConfiguration *)config;
@property(weak) id navigationDelegate;
@property(readonly) UIScrollView *scrollView;
@property(readonly) NSURL *URL;
@property(readonly) WKWebViewConfiguration *configuration;
- (id)loadFileURL:(NSURL *)url allowingReadAccessToURL:(NSURL *)dir;
- (void)evaluateJavaScript:(NSString *)js completionHandler:(void (^)(id,NSError *))handler;
@end
@interface NSURLRequest : NSObject
@property(readonly) NSURL *URL;
@end
@interface WKNavigationAction : NSObject
@property(readonly) NSURLRequest *request;
@end
@interface WKFrameInfo : NSObject
- (BOOL)isMainFrame;
@end
@interface WKScriptMessage : NSObject
@property(readonly) WKFrameInfo *frameInfo;
@property(readonly) WKWebView *webView;
@property(readonly) id body;
@end
@interface UNNotificationSound : NSObject
+ (instancetype)defaultSound;
@end
@interface UNMutableNotificationContent : NSObject
@property(copy) NSString *title,*body;
@property(copy) UNNotificationSound *sound;
@end
@interface UNTimeIntervalNotificationTrigger : NSObject
+ (instancetype)triggerWithTimeInterval:(double)delay repeats:(BOOL)flag;
@end
@interface UNNotificationRequest : NSObject
+ (instancetype)requestWithIdentifier:(NSString *)s content:(id)content trigger:(id)trigger;
@end
@interface UNUserNotificationCenter : NSObject
+ (instancetype)currentNotificationCenter;
- (void)requestAuthorizationWithOptions:(NSUInteger)options completionHandler:(void (^)(BOOL,NSError *))handler;
- (void)removeAllPendingNotificationRequests;
- (void)addNotificationRequest:(UNNotificationRequest *)request withCompletionHandler:(void (^)(NSError *))handler;
@end
extern int UIApplicationMain(int,char **,NSString *,NSString *);
extern NSString *NSHomeDirectory(void), *NSTemporaryDirectory(void);
