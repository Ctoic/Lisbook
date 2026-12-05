package org.lisbook.mobile;
import java.util.*;
/** Bounded provider inventory; the last activated book survives process death. */
final class ChapterQueue {
    private static final Map<String,List<LibriVox.Chapter>> known=new LinkedHashMap<String,List<LibriVox.Chapter>>(8,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,List<LibriVox.Chapter>> e){return size()>4;}
    };
    private static volatile List<LibriVox.Chapter> active=Collections.emptyList();
    static synchronized void remember(String book,List<LibriVox.Chapter> chapters){
        if(!DownloadStore.valid(book))return;List<LibriVox.Chapter> copy=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(LibriVox.Chapter c:chapters){if(copy.size()>=1000)break;if(book.equals(c.book)&&DownloadStore.valid(c.number)&&ids.add(c.number))copy.add(c);}
        if(!copy.isEmpty()){copy.sort(Comparator.comparingLong(c->Long.parseLong(c.number)));known.put(book,Collections.unmodifiableList(copy));}
    }
    private static final int MAX_SAVED=2*1024*1024;
    static String encode(String book,List<LibriVox.Chapter> chapters)throws org.json.JSONException{
        org.json.JSONArray items=new org.json.JSONArray();for(LibriVox.Chapter c:chapters){if(items.length()>=1000)break;if(book.equals(c.book))items.put(c.persisted());}
        return new org.json.JSONObject().put("book",book).put("items",items).toString();
    }
    static List<LibriVox.Chapter> decode(String book,String raw){
        if(!DownloadStore.valid(book)||raw==null||raw.length()>MAX_SAVED)return Collections.emptyList();
        try{org.json.JSONObject root=new org.json.JSONObject(raw);if(!book.equals(root.optString("book")))return Collections.emptyList();org.json.JSONArray items=root.getJSONArray("items");
            if(items.length()>1000)return Collections.emptyList();List<LibriVox.Chapter> out=new ArrayList<>();Set<String> ids=new HashSet<>();
            for(int i=0;i<items.length();i++){LibriVox.Chapter c=new LibriVox.Chapter(items.getJSONObject(i));if(!book.equals(c.book)||!ids.add(c.number))return Collections.emptyList();out.add(c);}
            out.sort(Comparator.comparingLong(c->Long.parseLong(c.number)));return Collections.unmodifiableList(out);
        }catch(Exception e){return Collections.emptyList();}
    }
    static synchronized void activate(android.content.Context ctx,String book){
        List<LibriVox.Chapter> previous=active,next=known.get(book);
        android.content.SharedPreferences prefs=ctx.getSharedPreferences("chapter-queue",android.content.Context.MODE_PRIVATE);
        if(next==null&&!previous.isEmpty()&&previous.get(0).book.equals(book))next=previous;
        if(next==null)next=decode(book,prefs.getString("last",""));
        active=next;
        if(!next.isEmpty())try{String raw=encode(book,next);if(raw.length()<=MAX_SAVED)prefs.edit().putString("last",raw).apply();}catch(org.json.JSONException ignored){}
    }
    static String following(String book,String number){List<LibriVox.Chapter> entries=forBook(book);for(int i=0;i+1<entries.size();i++)if(entries.get(i).number.equals(number))return entries.get(i+1).number;return "";}

    static List<LibriVox.Chapter> forBook(String book){List<LibriVox.Chapter> snapshot=active;return !snapshot.isEmpty()&&snapshot.get(0).book.equals(book)?snapshot:Collections.emptyList();}
    static void clear(){active=Collections.emptyList();}
    static LibriVox.Chapter find(String book,String number){for(LibriVox.Chapter c:forBook(book))if(c.number.equals(number))return c;return null;}
}
