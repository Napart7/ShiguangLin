package app.shiguanglin.local;

import java.util.regex.Pattern;

/** Stable release tags are v1.5 or v1.5.1, with an optional v prefix. */
final class ReleaseVersion {
    private static final Pattern VERSION=Pattern.compile("v?[0-9]{1,8}\\.[0-9]{1,8}(\\.[0-9]{1,8})?");
    static boolean valid(String s){return s!=null && VERSION.matcher(s).matches();}
    static int compare(String a,String b){
        if(!valid(a) || !valid(b))throw new IllegalArgumentException("Invalid version");
        String[] left=a.replace("v","").split("\\."),right=b.replace("v","").split("\\.");
        for(int i=0;i<3;i++){
            int n=i<left.length?Integer.parseInt(left[i]):0;
            int m=i<right.length?Integer.parseInt(right[i]):0;
            if(n!=m)return Integer.compare(n,m);
        }
        return 0;
    }
    static boolean apk(String name,String tag){
        return valid(tag) && ("ShiguangLin.apk".equals(name) ||
            ("ShiguangLin-"+tag.replace("v","")+".apk").equals(name));
    }
}
