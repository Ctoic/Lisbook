package org.lisbook.mobile;
import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;

final class DocumentStore {
    private static final Object LOCK=new Object();
    private final Context context;
    DocumentStore(Context c){context=c.getApplicationContext();}
    File root(){return new File(context.getFilesDir(),"ebooks");}
    static long limit(String kind){return "pdf".equals(kind)?32L*1024*1024:"epub".equals(kind)?64L*1024*1024:0;}
    static boolean key(String s){return s!=null&&s.matches("[a-f0-9]{32}");}
    static String id(String source){return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString().replace("-","");}
    File dir(String key){if(!key(key))throw new IllegalArgumentException("Invalid document key");return new File(root(),key);}
    File file(String key,String kind){if(limit(kind)==0)throw new IllegalArgumentException("Invalid format");return new File(dir(key),"book."+kind);}
    JSONObject get(String key){if(!key(key))return null;try{JSONObject o=new JSONObject(new String(new AtomicFile(new File(dir(key),"metadata.json")).readFully(),StandardCharsets.UTF_8));if(!key.equals(o.optString("key"))||limit(o.optString("kind"))==0)return null;File f=file(key,o.optString("kind"));return f.isFile()&&f.length()>0&&f.length()<=limit(o.optString("kind"))?o:null;}catch(Exception e){return null;}}
    List<JSONObject> list(){List<JSONObject> out=new ArrayList<>();File[] dirs=root().listFiles();if(dirs!=null)for(File d:dirs){JSONObject o=get(d.getName());if(o!=null)out.add(o);}out.sort(Comparator.comparing(o->o.optString("title")));return out;}
    static void validate(File file,String kind)throws Exception{
        if(file.length()<=0||file.length()>limit(kind))throw new IOException("File exceeds reader limit");
        if(kind.equals("pdf")){try(InputStream in=new FileInputStream(file)){byte[] b=new byte[5];new DataInputStream(in).readFully(b);if(!new String(b,StandardCharsets.US_ASCII).equals("%PDF-"))throw new IOException("Not a PDF");}}
        else try(ZipFile z=new ZipFile(file)){if(z.size()>10000)throw new IOException("Too many EPUB entries");ZipEntry mime=z.getEntry("mimetype");if(mime==null||mime.getSize()!=20||z.getEntry("META-INF/container.xml")==null)throw new IOException("Not an EPUB");try(InputStream in=z.getInputStream(mime)){byte[] b=new byte[20];new DataInputStream(in).readFully(b);if(!new String(b,StandardCharsets.US_ASCII).equals("application/epub+zip"))throw new IOException("Invalid EPUB");}}
    }
    String save(EbookCatalog.Entry e,EbookCatalog.Choice f)throws Exception{
        synchronized(LOCK){
            String key=id("ia:"+e.id+":"+f.name);if(get(key)!=null)return key;
            if(EbookCatalog.files(e.id).stream().noneMatch(x->x.name.equals(f.name)&&x.kind.equals(f.kind)&&x.size==f.size))throw new IOException("File no longer available for unrestricted download");
            File d=dir(key);if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Storage unavailable");
            long used=0;for(JSONObject o:list())used+=file(o.optString("key"),o.optString("kind")).length();if(used+f.size>512L*1024*1024||d.getUsableSpace()<f.size+1048576)throw new IOException("Storage limit reached");
            File part=new File(d,"book.part"),dest=file(key,f.kind);HttpsURLConnection c=EbookCatalog.connect(EbookCatalog.url(e.id,f.name),true);
            try{if(c.getContentLengthLong()>f.size)throw new IOException("File too large");
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part)){byte[] b=new byte[16384];long n=0;int len;while((len=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();n+=len;if(n>f.size)throw new IOException("File exceeds advertised size");out.write(b,0,len);}if(n!=f.size)throw new IOException("Incomplete document");out.getFD().sync();}
                validate(part,f.kind);if(!part.renameTo(dest))throw new IOException("Unable to save file");
                AtomicFile meta=new AtomicFile(new File(d,"metadata.json"));FileOutputStream out=meta.startWrite();try{out.write(new JSONObject().put("key",key).put("title",e.title).put("author",e.author).put("kind",f.kind).put("source","Internet Archive").put("item",e.id).toString().getBytes(StandardCharsets.UTF_8));meta.finishWrite(out);}catch(Exception ex){meta.failWrite(out);dest.delete();throw ex;}EbookArt.preserve(context,e.id,key);return key;
            }finally{c.disconnect();part.delete();}
        }
    }
    void remove(String key)throws IOException{synchronized(LOCK){JSONObject o=get(key);if(o==null)return;if(!file(key,o.optString("kind")).delete())throw new IOException("Unable to delete");new AtomicFile(new File(dir(key),"metadata.json")).delete();new AtomicFile(new File(dir(key),"cover.jpg")).delete();dir(key).delete();}}
}
