package org.lisbook.mobile;

import android.net.Uri;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Only the public catalogue and its Archive.org MP3 files; no accounts or uploads. */
final class LibriVox {
    static final String API="https://librivox.org/api/feed/audiobooks/";
    static final int PAGE=20,MAX_OFFSET=10000,MAX_JSON=4*1024*1024,MAX_AUDIO=100*1024*1024;
    static final class Book {
        final String id,title,author,language,duration,archive,cover;
        JSONArray sections;
        Book(JSONObject b)throws JSONException{
            id=b.getString("id");if(!id.matches("[1-9][0-9]{0,9}"))throw new JSONException("Invalid book ID");
            title=clean(b.optString("title","Untitled"),300);
            language=clean(b.optString("language","Unknown"),60);duration=clean(b.optString("totaltime",""),30);
            JSONArray authors=b.optJSONArray("authors");List<String> names=new ArrayList<>();
            if(authors!=null)for(int i=0;i<Math.min(authors.length(),10);i++){JSONObject a=authors.optJSONObject(i);if(a!=null)names.add(clean(a.optString("first_name")+" "+a.optString("last_name"),120).trim());}
            archive=b.optString("url_iarchive");String officialCover=CoverArt.choose(b.optString("coverart_thumbnail",""),b.optString("coverart_jpg",""));String aid=archiveId(archive);cover=officialCover.isEmpty()&&aid!=null?"https://archive.org/services/img/"+aid:officialCover;author=names.isEmpty()?"Unknown author":String.join(", ",names);sections=b.optJSONArray("sections");
        }
    }
    static final class Chapter {
        final String book,number,title,bookTitle,author,url,cover;
        Chapter(Book b,JSONObject s,int index)throws Exception{
            book=b.id;number=String.valueOf(index+1);title=clean(s.optString("title","Chapter "+number),200);bookTitle=b.title;author=b.author;cover=b.cover;
            url=audioUrl(s.optString("listen_url")).toString();
        }
        // Revalidate the provider identity on restoration; never trust a saved redirect.
        Chapter(JSONObject saved)throws Exception{
            book=saved.getString("book");number=saved.getString("number");
            if(!DownloadStore.valid(book)||!DownloadStore.valid(number))throw new JSONException("Invalid chapter identity");
            title=clean(saved.getString("title"),200);bookTitle=clean(saved.getString("bookTitle"),300);author=clean(saved.optString("author"),1200);
            String raw=saved.getString("url");if(raw.length()>2048)throw new IOException("Audio URL too long");url=audioUrl(raw).toString();cover=CoverArt.choose(saved.optString("cover"),"");
        }
        JSONObject persisted()throws JSONException{return json().put("url",url);}
        JSONObject json()throws JSONException{return new JSONObject().put("book",book).put("number",number).put("title",title).put("bookTitle",bookTitle).put("author",author).put("source","LibriVox / Internet Archive").put("cover",cover);}
    }
    static String clean(String s,int limit){s=s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").trim();return s.length()>limit?s.substring(0,limit):s;}
    static URI audioUrl(String raw)throws Exception{
        URI u=new URI(raw.trim());String h=u.getHost();
        if(h==null||u.getUserInfo()!=null||u.getPort()!=-1||u.getFragment()!=null)throw new IOException("Invalid audio address");
        h=h.toLowerCase(Locale.ROOT);
        if(!h.equals("archive.org")&&!h.endsWith(".archive.org"))throw new IOException("Unsupported audio host");
        if("http".equalsIgnoreCase(u.getScheme()))u=new URI("https"+u.toString().substring(4));
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getPath()==null||!u.getPath().toLowerCase(Locale.ROOT).endsWith(".mp3"))throw new IOException("Unsupported audio format");
        return u;
    }
    private static HttpsURLConnection connect(URI uri)throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent","Lisbook/1.0 (public audiobook client)");return c;
    }
    private static long lastRequest=0;
    static final class CataloguePage {
        final List<Book> books;
        final boolean hasNext;
        CataloguePage(List<Book> books,boolean hasNext){this.books=books;this.hasNext=hasNext;}
    }
    static List<Book> catalogue(String field,String query,int offset,String id)throws Exception{
        return cataloguePage(field,query,offset,id).books;
    }
    static synchronized CataloguePage cataloguePage(String field,String query,int offset,String id)throws Exception{
        long delay=3500-(android.os.SystemClock.elapsedRealtime()-lastRequest);if(lastRequest!=0&&delay>0)Thread.sleep(delay);
        Uri.Builder b=Uri.parse(API).buildUpon().appendQueryParameter("format","json").appendQueryParameter("coverart","1").appendQueryParameter("limit",id==null?String.valueOf(PAGE):"1");
        if(id!=null){if(!id.matches("[1-9][0-9]{0,9}"))throw new IOException("Invalid ID");b.appendQueryParameter("id",id).appendQueryParameter("extended","1");}
        else{b.appendQueryParameter("extended","1");b.appendQueryParameter("offset",String.valueOf(Math.max(0,Math.min(offset,MAX_OFFSET)))).appendQueryParameter("sort_order","asc");if(!query.isEmpty()){if(!Arrays.asList("title","author","genre").contains(field)||query.length()>100)throw new IOException("Invalid search");b.appendQueryParameter(field,query);}}
        lastRequest=android.os.SystemClock.elapsedRealtime();
        HttpsURLConnection c=connect(new URI(b.build().toString()));
        try{
            c.setRequestProperty("Accept","application/json");
            int code=c.getResponseCode();if(code==404)return new CataloguePage(Collections.emptyList(),false);if(code!=200)throw new IOException("Catalogue HTTP "+code);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_JSON)throw new IOException("Catalogue response too large");out.write(buf,0,n);}}
            JSONArray books=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).optJSONArray("books");
            List<Book> list=new ArrayList<>();if(books!=null)for(int i=0;i<Math.min(books.length(),PAGE);i++)try{list.add(new Book(books.getJSONObject(i)));}catch(JSONException ignored){}
            return new CataloguePage(list,id==null&&offset<MAX_OFFSET&&books!=null&&books.length()>=PAGE);
        }finally{c.disconnect();}
    }
    static String archiveId(String raw){
        try{URI u=new URI(raw);if(!Arrays.asList("http","https").contains(u.getScheme())||!Arrays.asList("archive.org","www.archive.org").contains(u.getHost())||u.getPort()!=-1||u.getUserInfo()!=null)return null;
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("^/(?:details|download)/([A-Za-z0-9_.-]{1,180})/?$").matcher(u.getPath());return m.matches()&&!m.group(1).equals(".")&&!m.group(1).equals("..")?m.group(1):null;
        }catch(Exception e){return null;}
    }
    static List<Chapter> listedChapters(Book book){List<Chapter> out=new ArrayList<>();if(book.sections!=null)for(int i=0;i<Math.min(1000,book.sections.length());i++)try{out.add(new Chapter(book,book.sections.getJSONObject(i),i));}catch(Exception ignored){}return out;}
    /** Publish only books with a positively checked audio endpoint. No speculative availability. */
    static List<Book> available(List<Book> raw)throws InterruptedException{
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(5);try{
            List<java.util.concurrent.Callable<Boolean>> tasks=new ArrayList<>();for(Book b:raw)tasks.add(()->{List<Chapter> tracks=listedChapters(b);for(int i=0;i<Math.min(2,tracks.size());i++)if(probe(tracks.get(i).url))return true;return false;});
            List<java.util.concurrent.Future<Boolean>> results=pool.invokeAll(tasks,18,java.util.concurrent.TimeUnit.SECONDS);List<Book> confirmed=new ArrayList<>();for(int i=0;i<results.size();i++)try{if(results.get(i).get())confirmed.add(raw.get(i));}catch(java.util.concurrent.ExecutionException|java.util.concurrent.CancellationException ignored){}return confirmed;
        }finally{pool.shutdownNow();}
    }
    static boolean probe(String raw){try{URI u=audioUrl(raw);for(int hop=0;hop<4&&!Thread.currentThread().isInterrupted();hop++){HttpsURLConnection c=connect(u);c.setConnectTimeout(3500);c.setReadTimeout(3500);try{c.setRequestMethod("HEAD");int code=c.getResponseCode();if(code>=300&&code<400){String loc=c.getHeaderField("Location");if(loc==null)return false;u=audioUrl(u.resolve(loc).toString());continue;}String type=c.getContentType();return (code==200||code==206)&&c.getContentLengthLong()!=0&&(type==null||type.toLowerCase(Locale.ROOT).startsWith("audio/")||type.toLowerCase(Locale.ROOT).startsWith("application/octet-stream"));}finally{c.disconnect();}}}catch(Exception ignored){}return false;}
    static List<Chapter> chapters(Book book)throws Exception{
        List<Chapter> out=new ArrayList<>();
        if(book.sections!=null)for(int i=0;i<Math.min(1000,book.sections.length());i++)try{out.add(new Chapter(book,book.sections.getJSONObject(i),i));}catch(Exception ignored){}
        if(!out.isEmpty())return out;
        String id=archiveId(book.archive);if(id==null)return out;
        HttpsURLConnection c=connect(new URI("https://archive.org/metadata/"+id));
        try{
            if(c.getResponseCode()!=200)return out;
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(bytes.size()+n>MAX_JSON)throw new IOException("Archive metadata too large");bytes.write(buf,0,n);}}
            JSONObject data=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8)),meta=data.optJSONObject("metadata");
            if(meta==null||!id.equals(meta.optString("identifier"))||"true".equals(meta.optString("access_restricted_item")))return out;
            JSONArray files=data.optJSONArray("files");if(files==null)return out;
            List<JSONObject> low=new ArrayList<>(),original=new ArrayList<>(),other=new ArrayList<>();
            for(int i=0;i<files.length();i++){JSONObject file=files.optJSONObject(i);if(file==null)continue;String name=file.optString("name");
                if(!name.toLowerCase(Locale.ROOT).endsWith(".mp3")||name.contains("/")||name.contains("\\")||name.chars().anyMatch(x->x<32)||"true".equals(file.optString("private")))continue;
                if(name.toLowerCase(Locale.ROOT).endsWith("64kb.mp3")||"64Kbps MP3".equals(file.optString("format")))low.add(file);
                if("original".equals(file.optString("source")))original.add(file);
                if(!name.toLowerCase(Locale.ROOT).endsWith("128kb.mp3")&&!name.toLowerCase(Locale.ROOT).endsWith("64kb.mp3"))other.add(file);
            }
            List<JSONObject> chosen=!low.isEmpty()?low:!original.isEmpty()?original:other;
            chosen.sort(Comparator.comparing(x->x.optString("name").replaceAll("\\d+", "0000000000$0").replaceAll("0+(\\d{10})","$1"),String.CASE_INSENSITIVE_ORDER));
            for(int i=0;i<Math.min(1000,chosen.size());i++){JSONObject file=chosen.get(i);String name=file.optString("name");
                JSONObject section=new JSONObject().put("title",file.optString("title",name)).put("listen_url","https://archive.org/download/"+id+"/"+Uri.encode(name));out.add(new Chapter(book,section,i));}
            return out;
        }finally{c.disconnect();}
    }
    static String resolveStream(String raw)throws Exception{
        URI u=audioUrl(raw);
        for(int i=0;i<=5;i++){HttpsURLConnection c=connect(u);try{c.setRequestMethod("HEAD");int code=c.getResponseCode();
            if(code>=300&&code<400){String location=c.getHeaderField("Location");if(location==null)throw new IOException("Missing redirect");u=audioUrl(u.resolve(location).toString());continue;}
            if(code==200||code==206)return u.toString();throw new IOException("Audio unavailable");
        }finally{c.disconnect();}}
        throw new IOException("Too many redirects");
    }
    static final class HttpFailure extends IOException{final int code;HttpFailure(int code){super("HTTP "+code);this.code=code;}}
    static final class StorageFailure extends IOException{StorageFailure(String s){super(s);}}
    static boolean retryable(Exception e){return e instanceof java.net.SocketException||e instanceof java.net.SocketTimeoutException||e instanceof java.net.UnknownHostException||(e instanceof HttpFailure&&(((HttpFailure)e).code==429||((HttpFailure)e).code>=500));}
    static String downloadError(Exception e){if(e instanceof HttpFailure){int code=((HttpFailure)e).code;return code==404?"Audio introuvable (HTTP 404).":code==403?"Accès refusé par la source (HTTP 403).":code==429?"Source temporairement saturée (HTTP 429).":"Serveur audio : HTTP "+code+".";}if(e instanceof StorageFailure)return "Stockage : "+e.getMessage();if(e instanceof java.net.UnknownHostException)return "Connexion : serveur audio introuvable (DNS).";if(e instanceof TransferTimeout)return "Connexion : délai dépassé ("+e.getMessage()+"). Réessayez sur un autre réseau.";if(e instanceof java.net.SocketTimeoutException)return "Connexion : délai de réponse dépassé.";if(e instanceof javax.net.ssl.SSLException)return "Connexion sécurisée au serveur impossible.";if(e instanceof java.net.SocketException)return "Connexion interrompue pendant le transfert.";if(e instanceof InterruptedIOException)return "Transfert interrompu.";String m=e.getMessage();if(m!=null&&Arrays.asList("Unsupported audio host","Unsupported audio format","Invalid audio address","Invalid redirect","Too many redirects","Not audio","Unrecognized MP3 header","Incomplete audio","Chapter exceeds 100 MiB","Chapter exceeds 100 MiB or is empty").contains(m))return "Audio : "+m;return "Téléchargement impossible ("+e.getClass().getSimpleName()+").";}
    static final int TRANSFER_CONNECT_MS=30000,TRANSFER_READ_MS=90000;
    static final class TransferTimeout extends java.net.SocketTimeoutException{TransferTimeout(String phase,java.net.SocketTimeoutException cause){super(phase);initCause(cause);}}
    interface Progress{void update(long bytes,long total);}
    static URI canonicalAudio(String raw)throws Exception{
        URI u=audioUrl(raw);if("www.archive.org".equalsIgnoreCase(u.getHost())&&u.getRawQuery()==null)return audioUrl("https://archive.org"+u.getRawPath());return u;
    }
    static URI alternateAudio(URI original,JSONObject data)throws Exception{
        String path=original.getPath();if(path==null||!path.startsWith("/download/"))return original;String[] parts=path.split("/",-1);if(parts.length!=4||!parts[2].matches("[A-Za-z0-9_.-]{1,180}")||parts[2].equals(".")||parts[2].equals("..")||parts[3].isEmpty()||parts[3].contains("\\")||parts[3].chars().anyMatch(x->x<32))return original;
        String id=parts[2],name=parts[3];JSONObject meta=data.optJSONObject("metadata");if(meta==null||!id.equals(meta.optString("identifier"))||"true".equalsIgnoreCase(meta.optString("access_restricted_item")))return original;
        JSONArray files=data.optJSONArray("files");boolean found=false;if(files!=null)for(int i=0;i<files.length();i++){JSONObject file=files.optJSONObject(i);if(file!=null&&name.equals(file.optString("name"))&&!"true".equalsIgnoreCase(file.optString("private"))){found=true;break;}}
        if(!found)return original;String dir=data.optString("dir");if(!dir.matches("/(?:[0-9]+/)?items/"+java.util.regex.Pattern.quote(id)))return original;
        for(String key:new String[]{"d2","d1"}){String host=data.optString(key);if(host.matches("ia[0-9]+(?:\\.[a-z0-9-]+)*\\.archive\\.org"))return audioUrl("https://"+host+dir+"/"+Uri.encode(name));}return original;
    }
    static URI alternateAudio(URI original){
        try{String path=original.getPath();if(path==null||!path.startsWith("/download/"))return original;String[] parts=path.split("/",-1);if(parts.length!=4||!parts[2].matches("[A-Za-z0-9_.-]{1,180}")||parts[2].equals(".")||parts[2].equals(".."))return original;
            HttpsURLConnection c=connect(new URI("https://archive.org/metadata/"+parts[2]));c.setConnectTimeout(8000);c.setReadTimeout(12000);
            try{if(c.getResponseCode()!=200)return original;ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_JSON)return original;out.write(buf,0,n);}}return alternateAudio(original,new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)));}finally{c.disconnect();}
        }catch(Exception e){return original;}
    }
    static void download(Chapter chapter,File stage,Progress progress,java.util.concurrent.atomic.AtomicBoolean cancelled)throws Exception{download(chapter,stage,progress,cancelled,false);}
    static void download(Chapter chapter,File stage,Progress progress,java.util.concurrent.atomic.AtomicBoolean cancelled,boolean alternate)throws Exception{
        URI u=canonicalAudio(chapter.url);if(alternate&&!cancelled.get())u=alternateAudio(u);
        for(int hop=0;hop<=5;hop++){
            if(cancelled.get())throw new InterruptedIOException("Download cancelled");
            HttpsURLConnection c=connect(u);c.setConnectTimeout(TRANSFER_CONNECT_MS);c.setReadTimeout(TRANSFER_READ_MS);c.setRequestProperty("Accept","audio/mpeg, application/octet-stream");c.setRequestProperty("Accept-Encoding","identity");String phase="réponse du serveur";
            try{
                if(cancelled.get())throw new InterruptedIOException("Download cancelled");int code=c.getResponseCode();
                if(code>=300&&code<400){String location=c.getHeaderField("Location");if(location==null||hop==5)throw new IOException("Invalid redirect");u=audioUrl(u.resolve(location).toString());continue;}
                if(code!=200)throw new HttpFailure(code);
                String type=c.getContentType();if(type!=null&&!type.toLowerCase(Locale.ROOT).startsWith("audio/")&&!type.toLowerCase(Locale.ROOT).startsWith("application/octet-stream"))throw new IOException("Not audio");
                long total=c.getContentLengthLong(),done=0;if(total>MAX_AUDIO||total==0)throw new IOException("Chapter exceeds 100 MiB or is empty");if(total>0&&stage.getParentFile().getUsableSpace()<total+1048576)throw new StorageFailure("espace insuffisant pour ce chapitre");
                phase="réception des données audio";progress.update(0,total);
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(stage)){
                    byte[] buf=new byte[64*1024];int n;long last=0;
                    while((n=in.read(buf))!=-1){if(cancelled.get())throw new InterruptedIOException("Download cancelled");done+=n;if(done>MAX_AUDIO)throw new IOException("Chapter exceeds 100 MiB");out.write(buf,0,n);if(done-last>=262144){progress.update(done,total);last=done;}}
                    if(done==0||(total>=0&&total!=done))throw new IOException("Incomplete audio");out.getFD().sync();
                }
                // Reject HTML/error payloads even when a server reports octet-stream.
                try(RandomAccessFile in=new RandomAccessFile(stage,"r")){int a=in.read(),b=in.read(),d=in.read();if(!((a=='I'&&b=='D'&&d=='3')||(a==255&&(b&224)==224)))throw new IOException("Unrecognized MP3 header");}
                progress.update(done,total);return;
            }catch(java.net.SocketTimeoutException e){throw new TransferTimeout(phase,e);}finally{c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
}
