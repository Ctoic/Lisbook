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
    static final int PAGE=20,MAX_JSON=4*1024*1024,MAX_AUDIO=100*1024*1024;
    static final class Book {
        final String id,title,author,language,duration;
        final JSONArray sections;
        Book(JSONObject b)throws JSONException{
            id=b.getString("id");if(!id.matches("[1-9][0-9]{0,9}"))throw new JSONException("Invalid book ID");
            title=clean(b.optString("title","Untitled"),300);
            language=clean(b.optString("language","Unknown"),60);duration=clean(b.optString("totaltime",""),30);
            JSONArray authors=b.optJSONArray("authors");List<String> names=new ArrayList<>();
            if(authors!=null)for(int i=0;i<Math.min(authors.length(),10);i++){JSONObject a=authors.optJSONObject(i);if(a!=null)names.add(clean(a.optString("first_name")+" "+a.optString("last_name"),120).trim());}
            author=names.isEmpty()?"Unknown author":String.join(", ",names);sections=b.optJSONArray("sections");
        }
    }
    static final class Chapter {
        final String book,number,title,bookTitle,author,url;
        Chapter(Book b,JSONObject s,int index)throws Exception{
            book=b.id;number=String.valueOf(index+1);title=clean(s.optString("title","Chapter "+number),200);bookTitle=b.title;author=b.author;
            url=audioUrl(s.optString("listen_url")).toString();
        }
        JSONObject json()throws JSONException{return new JSONObject().put("book",book).put("number",number).put("title",title).put("bookTitle",bookTitle).put("author",author).put("source","LibriVox / Internet Archive");}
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
    static synchronized List<Book> catalogue(String field,String query,int offset,String id)throws Exception{
        long delay=3500-(android.os.SystemClock.elapsedRealtime()-lastRequest);if(lastRequest!=0&&delay>0)Thread.sleep(delay);
        Uri.Builder b=Uri.parse(API).buildUpon().appendQueryParameter("format","json").appendQueryParameter("limit",id==null?String.valueOf(PAGE):"1");
        if(id!=null){if(!id.matches("[1-9][0-9]{0,9}"))throw new IOException("Invalid ID");b.appendQueryParameter("id",id).appendQueryParameter("extended","1");}
        else{b.appendQueryParameter("offset",String.valueOf(Math.max(0,Math.min(offset,10000)))).appendQueryParameter("sort_order","desc");if(!query.isEmpty()){if(!Arrays.asList("title","author","genre").contains(field)||query.length()>100)throw new IOException("Invalid search");b.appendQueryParameter(field,query);}}
        lastRequest=android.os.SystemClock.elapsedRealtime();
        HttpsURLConnection c=connect(new URI(b.build().toString()));
        try{
            c.setRequestProperty("Accept","application/json");
            int code=c.getResponseCode();if(code==404)return Collections.emptyList();if(code!=200)throw new IOException("Catalogue HTTP "+code);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_JSON)throw new IOException("Catalogue response too large");out.write(buf,0,n);}}
            JSONArray books=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).optJSONArray("books");
            List<Book> list=new ArrayList<>();if(books!=null)for(int i=0;i<Math.min(books.length(),PAGE);i++)try{list.add(new Book(books.getJSONObject(i)));}catch(JSONException ignored){}
            return list;
        }finally{c.disconnect();}
    }
    interface Progress{void update(long bytes,long total);}
    static void download(Chapter chapter,File stage,Progress progress,java.util.concurrent.atomic.AtomicBoolean cancelled)throws Exception{
        URI u=audioUrl(chapter.url);
        for(int hop=0;hop<=5;hop++){
            if(cancelled.get())throw new InterruptedIOException("Download cancelled");
            HttpsURLConnection c=connect(u);
            try{
                int code=c.getResponseCode();
                if(code>=300&&code<400){String location=c.getHeaderField("Location");if(location==null||hop==5)throw new IOException("Invalid redirect");u=audioUrl(u.resolve(location).toString());continue;}
                if(code!=200)throw new IOException("Audio HTTP "+code);
                String type=c.getContentType();if(type!=null&&!type.toLowerCase(Locale.ROOT).startsWith("audio/")&&!type.toLowerCase(Locale.ROOT).startsWith("application/octet-stream"))throw new IOException("Not audio");
                long total=c.getContentLengthLong(),done=0;if(total>MAX_AUDIO||total==0)throw new IOException("Chapter exceeds 100 MiB or is empty");
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(stage)){
                    byte[] buf=new byte[64*1024];int n;long last=0;
                    while((n=in.read(buf))!=-1){if(cancelled.get())throw new InterruptedIOException("Download cancelled");done+=n;if(done>MAX_AUDIO)throw new IOException("Chapter exceeds 100 MiB");out.write(buf,0,n);if(done-last>=262144){progress.update(done,total);last=done;}}
                    if(done==0||(total>=0&&total!=done))throw new IOException("Incomplete audio");out.getFD().sync();
                }
                // Reject HTML/error payloads even when a server reports octet-stream.
                try(RandomAccessFile in=new RandomAccessFile(stage,"r")){int a=in.read(),b=in.read(),d=in.read();if(!((a=='I'&&b=='D'&&d=='3')||(a==255&&(b&224)==224)))throw new IOException("Unrecognized MP3 header");}
                progress.update(done,total);return;
            }finally{c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
}
