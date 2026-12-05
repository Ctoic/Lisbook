package org.lisbook.mobile;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

/** Only staged APK files; read-only URI grants to the OS installer. */
public final class UpdateProvider extends ContentProvider {
    static final String AUTHORITY="org.lisbook.mobile.updates";
    static boolean name(String s){return s!=null&&s.matches("update-[0-9]+\\.apk");}
    static Uri uri(File f){return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(f.getName()).build();}
    private File resolve(Uri u)throws FileNotFoundException{
        if(!AUTHORITY.equals(u.getAuthority())||u.getPathSegments().size()!=1||!name(u.getLastPathSegment()))throw new FileNotFoundException();
        File dir=new File(getContext().getCacheDir(),"updates"),f=new File(dir,u.getLastPathSegment());
        try{if(!f.isFile()||!f.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()))throw new FileNotFoundException();}catch(IOException e){throw new FileNotFoundException();}
        return f;
    }
    public boolean onCreate(){return true;}
    public String getType(Uri u){return "application/vnd.android.package-archive";}
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(resolve(u),ParcelFileDescriptor.MODE_READ_ONLY);}
    public Cursor query(Uri u,String[] projection,String s,String[] a,String o){try{File f=resolve(u);String[] columns=projection==null?new String[]{"_display_name","_size"}:projection;MatrixCursor c=new MatrixCursor(columns);Object[] values=new Object[columns.length];for(int i=0;i<columns.length;i++)values[i]="_display_name".equals(columns[i])?"Lisbook.apk":"_size".equals(columns[i])?f.length():null;c.addRow(values);return c;}catch(FileNotFoundException e){return null;}}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
