package org.lisbook.mobile;

import android.content.Context;
import android.graphics.*;
import android.util.AtomicFile;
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
    static void bind(Context context,ImageView image,String id,String url,boolean network){
        if(!DownloadStore.valid(id))return;Context c=context.getApplicationContext();final Object request=new Object();image.setTag(request);
        java.lang.ref.WeakReference<ImageView> target=new java.lang.ref.WeakReference<>(image);
        IO.execute(()->{Bitmap b=read(saved(c,id));if(b==null)b=read(cached(c,id));
            if(b==null&&network&&!url.isEmpty())try{b=fetch(url);if(b!=null){File f=cached(c,id);write(f,b);trim(f.getParentFile());}}catch(Exception ignored){}
            if(b==null)return;
            if(new File(new DownloadStore(c).root(),id).isDirectory())try{write(saved(c,id),b);}catch(Exception ignored){}
            ImageView view=target.get();if(view==null){b.recycle();return;}final Bitmap result=b;view.post(()->{ImageView v=target.get();if(v!=null&&v.getTag()==request){v.setImageBitmap(result);v.setScaleType(ImageView.ScaleType.FIT_CENTER);if(v.getParent() instanceof android.widget.FrameLayout){android.widget.FrameLayout parent=(android.widget.FrameLayout)v.getParent();if(parent.getChildCount()>1&&parent.getChildAt(0)!=v)parent.getChildAt(0).setVisibility(android.view.View.INVISIBLE);}}else result.recycle();});
        });
    }
}
