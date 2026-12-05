package org.lisbook.mobile;
import android.content.Context;
import android.graphics.Bitmap;
import android.widget.ImageView;
import java.io.*;
import java.util.concurrent.*;

/** Namespaced archive artwork; private cached copies remain available offline. */
final class EbookArt {
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),new ThreadPoolExecutor.DiscardPolicy());
    static String url(String item){return EbookCatalog.id(item)?"https://archive.org/services/img/"+item:"";}
    static File cache(Context c,String item){if(!EbookCatalog.id(item))throw new IllegalArgumentException("Invalid item");return new File(new File(c.getCacheDir(),"ebook-art"),DocumentStore.id("cover:"+item)+".jpg");}
    static File saved(Context c,String key){return new File(new DocumentStore(c).dir(key),"cover.jpg");}
    static void preserve(Context context,String item,String key){if(!EbookCatalog.id(item)||!DocumentStore.key(key))return;Bitmap b=CoverArt.read(cache(context,item));if(b!=null)try{if(new DocumentStore(context).get(key)!=null)CoverArt.write(saved(context,key),b);}catch(IOException ignored){}finally{b.recycle();}}
    static void bind(Context context,ImageView image,String item,String key,boolean network){
        if(!EbookCatalog.id(item)&&!DocumentStore.key(key))return;Context c=context.getApplicationContext();Object token=new Object();image.setTag(token);java.lang.ref.WeakReference<ImageView> target=new java.lang.ref.WeakReference<>(image);
        IO.execute(()->{Bitmap b=DocumentStore.key(key)?CoverArt.read(saved(c,key)):null;
            if(b==null&&EbookCatalog.id(item)){File file=cache(c,item);b=CoverArt.read(file);if(b==null&&network)try{b=CoverArt.fetch(url(item));if(b!=null){CoverArt.write(file,b);CoverArt.trim(file.getParentFile());}}catch(Exception ignored){}}
            if(b==null)return;if(DocumentStore.key(key)&&new DocumentStore(c).get(key)!=null)try{CoverArt.write(saved(c,key),b);}catch(IOException ignored){}
            ImageView v=target.get();if(v==null){b.recycle();return;}Bitmap result=b;v.post(()->{ImageView view=target.get();if(view!=null&&view.getTag()==token){view.setImageBitmap(result);view.setScaleType(ImageView.ScaleType.FIT_CENTER);if(view.getParent() instanceof android.widget.FrameLayout){android.widget.FrameLayout parent=(android.widget.FrameLayout)view.getParent();if(parent.getChildCount()>1)parent.getChildAt(0).setVisibility(android.view.View.INVISIBLE);}}else result.recycle();});
        });
    }
}
