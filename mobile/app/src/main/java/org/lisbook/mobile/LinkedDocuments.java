package org.lisbook.mobile;
import android.content.Context;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.util.Size;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
/** Read only files already indexed from an authorized Storage Access Framework tree. */
final class LinkedDocuments {
    private static final ExecutorService THUMBS=Executors.newFixedThreadPool(2);
    private static final android.util.LruCache<String,Bitmap> CACHE=new android.util.LruCache<String,Bitmap>(12*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
    static String key(String uri){return DocumentStore.id("linked:"+uri);}
    static String title(String name){String t=name.replaceFirst("(?i)\\.(pdf|epub)$","").replaceAll("(?i)\\s*[_ ]*\\(Z-Library\\)","").replace('_',' ').trim();return t.isEmpty()?name:t;}
    static LibraryStore.Item find(Context c,String key){if(!DocumentStore.key(key))return null;LibraryStore store=new LibraryStore(c);try{for(LibraryStore.Item item:store.items())if(item.available&&DocumentStore.limit(item.kind)>0&&key(item.uri).equals(key)){for(LibraryStore.Root root:store.roots())if(root.uri.equals(item.root)&&store.online(root))return item;}return null;}catch(Exception e){return null;}finally{store.close();}}
    static InputStream open(Context c,LibraryStore.Item item)throws IOException{long limit=DocumentStore.limit(item.kind);if(limit<=0)throw new IOException("Format non pris en charge");InputStream raw=c.getContentResolver().openInputStream(Uri.parse(item.uri));if(raw==null)throw new IOException("Document indisponible");return new FilterInputStream(raw){long n;void check(int size)throws IOException{if(size>0&&(n+=size)>limit)throw new IOException("Document trop volumineux");}public int read()throws IOException{int x=in.read();check(x<0?0:1);return x;}public int read(byte[] b,int off,int len)throws IOException{int x=in.read(b,off,(int)Math.min(len,limit-n+1));check(x);return x;}public long skip(long x)throws IOException{long k=in.skip(Math.min(x,limit-n+1));if(k>0&&(n+=k)>limit)throw new IOException("Document trop volumineux");return k;}};}
    static void cover(Context c,FrameLayout box,String raw,String kind){Context app=c.getApplicationContext();ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.FIT_CENTER);box.addView(image,new FrameLayout.LayoutParams(-1,-1));Bitmap cached=CACHE.get(raw);if(cached!=null){image.setImageBitmap(cached);image.setBackgroundColor(android.graphics.Color.WHITE);return;}THUMBS.execute(()->{Bitmap bitmap=null;try{Uri uri=Uri.parse(raw);if(android.os.Build.VERSION.SDK_INT>=29)try{bitmap=app.getContentResolver().loadThumbnail(uri,new Size(240,360),null);}catch(Exception ignored){}if(bitmap==null&&kind.equals("pdf"))try(ParcelFileDescriptor fd=app.getContentResolver().openFileDescriptor(uri,"r")){if(fd!=null&&fd.getStatSize()>0&&fd.getStatSize()<=DocumentStore.limit("pdf"))try(PdfRenderer renderer=new PdfRenderer(fd)){if(renderer.getPageCount()>0)try(PdfRenderer.Page p=renderer.openPage(0)){float ratio=Math.min(240f/p.getWidth(),360f/p.getHeight());bitmap=Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*ratio)),Math.max(1,Math.round(p.getHeight()*ratio)),Bitmap.Config.ARGB_8888);bitmap.eraseColor(android.graphics.Color.WHITE);p.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);}}}if(bitmap!=null&&bitmap.getByteCount()<=1024*1024){CACHE.put(raw,bitmap);Bitmap result=bitmap;image.post(()->{if(image.isAttachedToWindow()){image.setImageBitmap(result);image.setBackgroundColor(android.graphics.Color.WHITE);}});}}catch(Exception ignored){}});}
}
