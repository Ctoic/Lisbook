package org.lisbook.mobile;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.List;

/** Private read-only provider for app-downloaded MP3s; no filesystem paths from callers. */
public final class DownloadProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        List<String> parts=uri.getPathSegments();
        if(!"r".equals(mode)||parts.size()!=2||!DownloadStore.AUTHORITY.equals(uri.getAuthority())||!DownloadStore.valid(parts.get(0))||!DownloadStore.valid(parts.get(1)))throw new FileNotFoundException();
        DownloadStore store=new DownloadStore(getContext());if(!store.saved(parts.get(0),parts.get(1)))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(store.audio(parts.get(0),parts.get(1)),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri u){return "audio/mpeg";}
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
