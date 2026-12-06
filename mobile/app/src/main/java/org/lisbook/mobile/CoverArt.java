package org.lisbook.mobile;

import android.content.Context;
import android.graphics.*;
import android.util.AtomicFile;
import android.util.LruCache;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Provider artwork only. No arbitrary hosts, unbounded image decoding or network on UI thread. */
final class CoverArt {
    private static final int MAX_BYTES=2*1024*1024,MAX_DIMENSION=4096,MAX_PIXELS=16000000;
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48),new ThreadPoolExecutor.DiscardPolicy());
    // Opening the audio player must not wait on a catalogue grid of queued thumbnails.
    private static final ThreadPoolExecutor PLAYBACK_IO=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final LruCache<String,Bitmap> PLAYBACK_ART=new LruCache<String,Bitmap>(6*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    static URI allowed(String raw)throws Exception{
        URI u=new URI(raw.trim());String h=u.getHost();
        if(h==null||u.getUserInfo()!=null||u.getPort()!=-1||u.getFragment()!=null)throw new IOException("Invalid artwork URL");
        h=h.toLowerCase(Locale.ROOT);
        if(!h.equals("librivox.org")&&!h.endsWith(".librivox.org")&&!h.equals("archive.org")&&!h.endsWith(".archive.org"))throw new IOException("Artwork host not allowed");
        if("http".equalsIgnoreCase(u.getScheme()))u=new URI("https"+u.toString().substring(4));
        if(!"https".equalsIgnoreCase(u.getScheme()))throw new IOException("HTTPS required");
        return u;
    }
    static String choose(String thumb,String full){for(String url:new String[]{thumb,full})try{return allowed(url).toString();}catch(Exception ignored){}return "";}
    private static File saved(Context c,String id){return new File(new File(new DownloadStore(c).root(),id),"cover.jpg");}
    private static File cached(Context c,String id){return new File(new File(c.getCacheDir(),"book-art"),id+".jpg");}
    static Bitmap decode(byte[] bytes){
        BitmapFactory.Options info=new BitmapFactory.Options();info.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,info);
        if(info.outWidth<=0||info.outHeight<=0||info.outWidth>MAX_DIMENSION||info.outHeight>MAX_DIMENSION||(long)info.outWidth*info.outHeight>MAX_PIXELS)return null;
        if(!Arrays.asList("image/jpeg","image/png","image/webp").contains(info.outMimeType))return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=1;while(Math.max(info.outWidth,info.outHeight)/opts.inSampleSize>768)opts.inSampleSize*=2;
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
    }
    static Bitmap read(File f){
        if(!f.isFile()||f.length()<=0||f.length()>MAX_BYTES)return null;
        try(FileInputStream in=new FileInputStream(f)){return decode(bounded(in));}catch(Exception e){return null;}
    }
    private static byte[] bounded(InputStream in)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(bytes.size()+n>MAX_BYTES)throw new IOException("Artwork too large");bytes.write(buf,0,n);}
        return bytes.toByteArray();
    }
    static Bitmap fetch(String url)throws Exception{
        URI u=allowed(url);
        for(int i=0;i<4;i++){
            HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent","Lisbook/1.0 (public audiobook client)");
            try{int code=c.getResponseCode();if(code>=300&&code<400){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Missing redirect");u=allowed(u.resolve(loc).toString());continue;}
                if(code!=200||c.getContentLengthLong()>MAX_BYTES)throw new IOException("Artwork unavailable");
                try(InputStream in=c.getInputStream()){return decode(bounded(in));}
            }finally{c.disconnect();}
        }return null;
    }
    static synchronized void write(File file,Bitmap bitmap)throws IOException{
        File parent=file.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())return;
        AtomicFile atomic=new AtomicFile(file);FileOutputStream out=atomic.startWrite();
        try{if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Artwork encode failed");atomic.finishWrite(out);}catch(Exception e){atomic.failWrite(out);throw new IOException(e);}
    }
    static synchronized void trim(File dir){File[] files=dir.listFiles(f->f.isFile()&&f.getName().endsWith(".jpg"));if(files==null)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified));for(int i=0;i<files.length-100;i++)files[i].delete();}
    static void preserve(Context c,String id){
        if(!DownloadStore.valid(id))return;Bitmap b=read(cached(c,id));if(b!=null)try{write(saved(c,id),b);}catch(IOException ignored){}finally{b.recycle();}
    }
    private static Bitmap load(Context c,String id,String url,boolean network){
        File offline=saved(c,id);
        Bitmap bitmap=read(offline);
        if(bitmap!=null)return bitmap;
        File cache=cached(c,id);
        bitmap=read(cache);
        if(bitmap==null&&network&&url!=null&&!url.isEmpty()){
            try{
                bitmap=fetch(url);
                if(bitmap!=null){write(cache,bitmap);trim(cache.getParentFile());}
            }catch(Exception ignored){}
        }
        if(bitmap!=null&&offline.getParentFile().isDirectory())try{write(offline,bitmap);}catch(Exception ignored){}
        return bitmap;
    }
    private static void showFallback(ImageView image,boolean visible){
        if(image.getParent() instanceof FrameLayout){
            FrameLayout parent=(FrameLayout)image.getParent();
            if(parent.getChildCount()>1&&parent.getChildAt(0)!=image){
                parent.getChildAt(0).setVisibility(visible?View.VISIBLE:View.INVISIBLE);
            }
        }
    }
    private static void display(ImageView image,Bitmap bitmap){
        if(bitmap==null)image.setImageDrawable(null);
        else image.setImageBitmap(bitmap);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        showFallback(image,bitmap==null);
    }
    static void bind(Context context,ImageView image,String id,String url,boolean network){
        if(!DownloadStore.valid(id))return;Context c=context.getApplicationContext();final Object request=new Object();image.setTag(request);
        java.lang.ref.WeakReference<ImageView> target=new java.lang.ref.WeakReference<>(image);
        IO.execute(()->{
            Bitmap bitmap=load(c,id,url,network);
            if(bitmap==null)return;
            ImageView view=target.get();
            if(view==null){bitmap.recycle();return;}
            view.post(()->{
                ImageView current=target.get();
                if(current!=null&&current.getTag()==request)display(current,bitmap);
                else bitmap.recycle();
            });
        });
    }
    // Playback views share the actual bitmap across activities. An invalid id clears
    // the artwork and invalidates a late response from the previous book.
    static void bindPlayback(Context context,ImageView image,String id,String url,boolean network){
        Object request=new Object();
        image.setTag(request);
        boolean book=DownloadStore.valid(id);
        Bitmap available=book?PLAYBACK_ART.get(id):null;
        display(image,available);
        if(available!=null||!book)return;
        Context c=context.getApplicationContext();
        java.lang.ref.WeakReference<ImageView> target=new java.lang.ref.WeakReference<>(image);
        PLAYBACK_IO.execute(()->{
            if(target.get()==null)return;
            Bitmap cached=PLAYBACK_ART.get(id);
            Bitmap artwork=cached!=null?cached:load(c,id,url,network);
            if(artwork==null)return;
            if(cached==null)PLAYBACK_ART.put(id,artwork);
            ImageView view=target.get();
            if(view==null)return;
            view.post(()->{
                ImageView current=target.get();
                if(current!=null&&current.getTag()==request)display(current,artwork);
            });
        });
    }
}
