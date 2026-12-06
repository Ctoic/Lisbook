package org.lisbook.mobile;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

final class EbookCatalog {
    private static final int ARCHIVE_PAGE_SIZE=20,GUTENDEX_PAGE_SIZE=32;

    static final class Page {
        final List<Entry> entries;
        final boolean hasNext;
        Page(List<Entry> entries,boolean hasNext){this.entries=entries;this.hasNext=hasNext;}
    }
    static final class Entry {
        final String id,title,author;
        Entry(String i,String t,String a){id=i;title=t;author=a;}
    }
    static final class Choice {
        final String name,kind;final long size;
        Choice(String n,String k,long s){name=n;kind=k;size=s;}
    }
    static boolean id(String s){return s!=null&&s.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,159}")&&!s.contains("..");}
    static boolean filename(String s){return s!=null&&!s.isEmpty()&&s.length()<=240&&!s.contains("/")&&!s.contains("\\")&&!s.contains("..")&&!s.matches(".*[\\p{Cntrl}].*");}
    static URI checked(String raw,boolean archive)throws Exception{
        URI u=new URI(raw);String h=u.getHost();
        if(!"https".equals(u.getScheme())||h==null||u.getPort()!=-1||u.getUserInfo()!=null||u.getFragment()!=null)throw new IOException("Unsafe URL");
        h=h.toLowerCase(Locale.ROOT);
        if(archive?!(h.equals("archive.org")||h.endsWith(".archive.org")):!h.equals("gutendex.com"))throw new IOException("Unexpected host");
        return u;
    }
    static HttpsURLConnection connect(String raw,boolean archive)throws Exception{
        URI u=checked(raw,archive);
        for(int i=0;i<5;i++){HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setRequestProperty("User-Agent","Lisbook/1.0 (public ebook client)");
            try{int code=c.getResponseCode();if(code==200)return c;if(code>=300&&code<400){String l=c.getHeaderField("Location");if(l==null)throw new IOException("Missing redirect");u=checked(u.resolve(l).toString(),archive);}else throw new IOException("Provider HTTP "+code);}
            catch(Exception e){c.disconnect();throw e;}c.disconnect();
        }throw new IOException("Too many redirects");
    }
    static JSONObject json(String raw,boolean archive)throws Exception{
        HttpsURLConnection c=connect(raw,archive);
        try(InputStream in=c.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("Catalogue too large");out.write(buf,0,n);}return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));}finally{c.disconnect();}
    }
    static Page search(boolean archive,String q,String lang,int page)throws Exception{
        Uri.Builder u;
        if(archive){
            String safe=q.replaceAll("[^\\p{L}\\p{N} .,'-]"," ").trim();
            String query="mediatype:texts AND licenseurl:*publicdomain* AND -access-restricted-item:true";
            if(!safe.isEmpty())query+=" AND (title:\""+safe+"\" OR creator:\""+safe+"\")";
            if(!lang.isEmpty())query+=" AND language:"+(lang.equals("fr")?"fre":"eng");
            u=Uri.parse("https://archive.org/advancedsearch.php").buildUpon().appendQueryParameter("q",query).appendQueryParameter("fl[]","identifier").appendQueryParameter("fl[]","title").appendQueryParameter("fl[]","creator").appendQueryParameter("rows",String.valueOf(ARCHIVE_PAGE_SIZE)).appendQueryParameter("output","json").appendQueryParameter("sort[]","downloads desc");
        }else{
            u=Uri.parse("https://gutendex.com/books/").buildUpon().appendQueryParameter("copyright","false").appendQueryParameter("mime_type","application/epub+zip");
            if(!q.isEmpty())u.appendQueryParameter("search",q);if(!lang.isEmpty())u.appendQueryParameter("languages",lang);
        }
        JSONObject data=json(u.appendQueryParameter("page",String.valueOf(page)).build().toString(),archive);
        return parsePage(data,archive,page);
    }
    static Page parsePage(JSONObject data,boolean archive,int page)throws IOException{
        JSONObject response=archive?data.optJSONObject("response"):data;
        JSONArray results=response==null?null:response.optJSONArray(archive?"docs":"results");
        if(results==null)throw new IOException("Missing catalogue results");
        boolean hasNext;
        if(archive){
            long total=response.optLong("numFound",-1);
            if(total<0)throw new IOException("Missing catalogue result count");
            hasNext=(long)page*ARCHIVE_PAGE_SIZE<total;
        }else{
            Object next=data.opt("next");
            if(next!=JSONObject.NULL&&!(next instanceof String))throw new IOException("Missing catalogue pagination");
            // The next value indicates another page. Requests always rebuild the configured provider URL.
            hasNext=next instanceof String&&!((String)next).isEmpty();
        }
        int limit=archive?ARCHIVE_PAGE_SIZE:GUTENDEX_PAGE_SIZE;
        List<Entry> entries=new ArrayList<>();
        for(int i=0;i<Math.min(results.length(),limit);i++){
            JSONObject item=results.optJSONObject(i);
            if(item==null)continue;
            String id=item.optString(archive?"identifier":"id");
            if(archive?!id(id):(!DownloadStore.valid(id)||!Boolean.FALSE.equals(item.opt("copyright"))))continue;
            JSONArray authors=item.optJSONArray("authors");
            JSONObject first=authors==null?null:authors.optJSONObject(0);
            String author=archive?item.optString("creator"):first==null?"":first.optString("name");
            entries.add(new Entry(id,LibriVox.clean(item.optString("title","Sans titre"),300),LibriVox.clean(author,150)));
        }
        return new Page(entries,hasNext);
    }
    static boolean restricted(JSONObject o){for(String k:new String[]{"access-restricted-item","is_dark","private","restricted","requires_login"}){String v=o.optString(k,"").toLowerCase(Locale.ROOT);if(!v.isEmpty()&&!Arrays.asList("false","0","no").contains(v))return true;}return false;}
    static boolean markedPublic(JSONObject m){
        if(m==null||!m.optString("mediatype").equals("texts")||restricted(m))return false;
        Object raw=m.opt("licenseurl");String s=raw instanceof JSONArray?((JSONArray)raw).optString(0):m.optString("licenseurl");
        try{URI u=new URI(s);String p=u.getPath();return ("http".equals(u.getScheme())||"https".equals(u.getScheme()))&&"creativecommons.org".equalsIgnoreCase(u.getHost())&&u.getUserInfo()==null&&u.getPort()==-1&&p!=null&&(p.startsWith("/publicdomain/mark/")||p.startsWith("/publicdomain/zero/"));}catch(Exception e){return false;}
    }
    static List<Choice> choices(JSONObject item){
        List<Choice> list=new ArrayList<>();if(restricted(item)||!markedPublic(item.optJSONObject("metadata")))return list;
        JSONArray files=item.optJSONArray("files");if(files==null)return list;
        for(int i=0;i<Math.min(files.length(),3000);i++){JSONObject f=files.optJSONObject(i);if(f==null||restricted(f))continue;String name=f.optString("name"),format=f.optString("format"),lower=name.toLowerCase(Locale.ROOT);String kind=lower.endsWith(".pdf")&&Arrays.asList("PDF","Text PDF","Additional Text PDF","Image Container PDF").contains(format)?"pdf":lower.endsWith(".epub")&&format.equals("EPUB")?"epub":"";
            long size=f.optLong("size",-1);if(filename(name)&&!kind.isEmpty()&&size>0&&size<=DocumentStore.limit(kind)&&list.stream().noneMatch(x->x.kind.equals(kind)))list.add(new Choice(name,kind,size));}
        return list;
    }
    static List<Choice> files(String id)throws Exception{if(!id(id))throw new IOException("Invalid item");return choices(json("https://archive.org/metadata/"+id,true));}
    static String url(String id,String file){if(!id(id)||!filename(file))throw new IllegalArgumentException("Invalid file");return "https://archive.org/download/"+id+"/"+Uri.encode(file);}
}
