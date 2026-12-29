package app.shiguanglin.local;

public final class ReleaseVersionTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("Unexpected release");}
    public static void main(String[] args){
        check(ReleaseVersion.compare("v1.3","1.5")<0);
        check(ReleaseVersion.compare("v1.5","1.5.0")==0);
        check(ReleaseVersion.compare("1.5.1","1.5")>0);
        check(ReleaseVersion.compare("v1.10.0","1.9.7")>0);
        check(ReleaseVersion.compare("v2.0","1.99")>0);
        for(String s:new String[]{"1","1.5-rc1","v1.5.2+dev","v1.100000000000000.1","","1.-1","v1.5/../",null})
            check(!ReleaseVersion.valid(s));
        check(ReleaseVersion.apk("ShiguangLin.apk","v1.6"));
        check(ReleaseVersion.apk("ShiguangLin-1.5.1.apk","v1.5.1"));
        check(!ReleaseVersion.apk("ShiguangLin-1.5.apk","v1.6"));
        check(!ReleaseVersion.apk("other.apk","v1.5"));
        System.out.println("Release version and APK selection checks passed");
    }
}
