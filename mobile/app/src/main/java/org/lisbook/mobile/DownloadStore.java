package org.lisbook.mobile;
import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class DownloadStore {
    static final String AUTHORITY="org.lisbook.mobile.downloads";
    private final Context context;
    DownloadStore(Context c){context=c.getApplicationContext();}
    File root(){return new File(context.getFilesDir(),"librivox");}
    static boolean valid(String s){return s!=null&&s.matches("[1-9][0-9]{0,9}");}
    File folder(String book,String number){if(!valid(book)||!valid(number))throw new IllegalArgumentException("Invalid ID");return new File(new File(root(),book),number);}
    File audio(String book,String number){return new File(folder(book,number),"chapter.mp3");}
    Uri uri(String book,String number){if(!valid(book)||!valid(number))throw new IllegalArgumentException("Invalid ID");return Uri.parse("content://"+AUTHORITY+"/"+book+"/"+number);}
    boolean saved(String book,String number){return audio(book,number).isFile()&&new File(folder(book,number),"metadata.json").isFile();}
    private static final Object LOCK=new Object();
    void save(LibriVox.Chapter chapter,LibriVox.Progress progress,java.util.concurrent.atomic.AtomicBoolean cancel)throws Exception{
        synchronized(LOCK){
        if(saved(chapter.book,chapter.number))return;
        File folder=folder(chapter.book,chapter.number);if(!folder.isDirectory()&&!folder.mkdirs())throw new LibriVox.StorageFailure("dossier inaccessible");
        if(folder.getUsableSpace()<1024*1024)throw new LibriVox.StorageFailure("espace insuffisant");
        File part=new File(folder,"chapter.part"),dest=audio(chapter.book,chapter.number);
        try{
            for(int attempt=0;;attempt++){try{LibriVox.download(chapter,part,progress,cancel,attempt>0);break;}catch(Exception e){part.delete();if(cancel.get()||attempt>=1||!LibriVox.retryable(e))throw e;progress.update(0,-1);Thread.sleep(2500);}}
            if(cancel.get())throw new InterruptedIOException("Download cancelled");
            if(!part.renameTo(dest))throw new LibriVox.StorageFailure("enregistrement du fichier impossible");
            AtomicFile meta=new AtomicFile(new File(folder,"metadata.json"));FileOutputStream out=meta.startWrite();
            try{out.write(chapter.json().toString().getBytes(StandardCharsets.UTF_8));meta.finishWrite(out);}catch(Exception e){meta.failWrite(out);dest.delete();throw e;}
        }finally{part.delete();}
        CoverArt.preserve(context,chapter.book);
        }
    }
    void remove(String book,String number)throws IOException{
        synchronized(LOCK){
            File folder=folder(book,number);
            File audio=audio(book,number);
            if(audio.exists()&&!audio.delete())throw new IOException("Unable to remove audio");
            new AtomicFile(new File(folder,"metadata.json")).delete();
            new File(folder,"chapter.part").delete();folder.delete();File parent=folder.getParentFile();File[] remaining=parent.listFiles(f->f.isDirectory()&&valid(f.getName()));if(remaining!=null&&remaining.length==0){new AtomicFile(new File(parent,"cover.jpg")).delete();parent.delete();}
        }
    }
    List<JSONObject> list(){
        List<JSONObject> items=new ArrayList<>();File[] books=root().listFiles();if(books==null)return items;
        for(File book:books){if(!valid(book.getName())||!book.isDirectory())continue;File[] chapters=book.listFiles();if(chapters==null)continue;
            for(File ch:chapters){if(!valid(ch.getName())||!saved(book.getName(),ch.getName()))continue;try{AtomicFile meta=new AtomicFile(new File(ch,"metadata.json"));JSONObject obj=new JSONObject(new String(meta.readFully(),StandardCharsets.UTF_8));if(book.getName().equals(obj.optString("book"))&&ch.getName().equals(obj.optString("number")))items.add(obj);}catch(Exception ignored){}}
        }
        items.sort(Comparator.comparing((JSONObject o)->o.optString("bookTitle")).thenComparingInt(o->o.optInt("number")));return items;
    }
}
