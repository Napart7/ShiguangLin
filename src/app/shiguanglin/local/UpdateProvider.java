package app.shiguanglin.local;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** A temporary, read-only URI grant for exactly one verified installer file. */
public final class UpdateProvider extends ContentProvider {
    static final String TYPE="application/vnd.android.package-archive";
    static Uri uri(Context c){
        return Uri.parse("content://"+c.getPackageName()+".updates/ShiguangLin.apk");
    }
    static File file(Context c){return new File(c.getCacheDir(),"ShiguangLin.apk");}
    private File resolve(Uri u){
        if(!uri(getContext()).equals(u))throw new IllegalArgumentException("Unknown file");
        return file(getContext());
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri u){resolve(u);return TYPE;}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(resolve(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String order){
        File f=resolve(u);
        String[] cols=projection!=null?projection:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor result=new MatrixCursor(cols,1);
        MatrixCursor.RowBuilder row=result.newRow();
        for(String col:cols){
            if(OpenableColumns.DISPLAY_NAME.equals(col))row.add(f.getName());
            else if(OpenableColumns.SIZE.equals(col))row.add(f.length());
            else row.add(null);
        }
        return result;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
