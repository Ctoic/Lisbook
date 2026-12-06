package org.lisbook.mobile;

import android.content.*;
import android.net.Uri;
import org.json.*;
import java.util.*;

/** Private, bounded history and favorites; no network or shared-storage access. */
final class ReadingState {
    static final String WEB_RESUME="web-document";
    private final SharedPreferences prefs;
    ReadingState(Context c){prefs=c.getApplicationContext().getSharedPreferences("reading-state",Context.MODE_PRIVATE);}
    static String key(Uri uri){if(uri!=null&&DownloadStore.AUTHORITY.equals(uri.getAuthority())&&uri.getPathSegments().size()==2)return "book:"+uri.getPathSegments().get(0);return uri==null?"":uri.toString();}
    boolean favorite(String key){return prefs.getStringSet("favorites",Collections.emptySet()).contains(key);}
    synchronized boolean toggle(String key){Set<String> keys=new HashSet<>(prefs.getStringSet("favorites",Collections.emptySet()));boolean on=!keys.remove(key);if(on)keys.add(key);prefs.edit().putStringSet("favorites",keys).apply();return on;}
    String collection(String key){return prefs.getString("collection:"+key,"");}
    void collection(String key,String value){if(key==null||key.isEmpty())return;String v=value.trim();if(v.length()>80)v=v.substring(0,80);SharedPreferences.Editor e=prefs.edit();if(v.isEmpty())e.remove("collection:"+key);else e.putString("collection:"+key,v);e.apply();}
    List<String> collections(){TreeSet<String> values=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(Map.Entry<String,?> e:prefs.getAll().entrySet())if(e.getKey().startsWith("collection:")&&e.getValue() instanceof String&&!((String)e.getValue()).isEmpty())values.add((String)e.getValue());return new ArrayList<>(values);}
    List<JSONObject> recent(){List<JSONObject> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("recent","[]"));for(int i=0;i<Math.min(a.length(),30);i++){JSONObject o=a.optJSONObject(i);if(o!=null)list.add(o);}}catch(JSONException ignored){}return list;}
    List<String> documents(){List<String> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("documents","[]"));for(int i=0;i<Math.min(a.length(),30);i++)if(DocumentStore.key(a.optString(i)))list.add(a.optString(i));}catch(JSONException ignored){}return list;}
    void openedDocument(String key){if(!DocumentStore.key(key))return;JSONArray a=new JSONArray();a.put(key);for(String k:documents())if(!k.equals(key)&&a.length()<30)a.put(k);prefs.edit().putString("documents",a.toString()).remove(WEB_RESUME).apply();}
    static boolean webDocumentKey(String key){return key!=null&&key.matches("sha256:[a-f0-9]{64}");}
    JSONObject webDocument(){
        try{
            JSONObject item=new JSONObject(prefs.getString(WEB_RESUME,"{}"));
            String name=item.optString("name");
            if(webDocumentKey(item.optString("key"))&&!name.isEmpty()&&name.length()<=160)return item;
        }catch(JSONException ignored){}
        return null;
    }
    void openedWebDocument(String key,String name){
        if(!webDocumentKey(key)||name==null)return;
        name=name.replaceAll("[\\p{Cntrl}]","").trim();
        if(name.isEmpty()||name.length()>160)return;
        try{prefs.edit().putString(WEB_RESUME,new JSONObject().put("key",key).put("name",name).toString()).apply();}
        catch(JSONException ignored){}
    }
    void forgetWebDocument(String key){
        JSONObject item=webDocument();
        if(item!=null&&item.optString("key").equals(key))prefs.edit().remove(WEB_RESUME).apply();
    }
    void catalogue(List<LibriVox.Book> books){JSONArray a=new JSONArray();for(LibriVox.Book b:books)try{if(a.length()<20)a.put(new JSONObject().put("id",b.id).put("title",b.title).put("author",b.author).put("cover",b.cover));}catch(JSONException ignored){}prefs.edit().putString("catalogue-verified-v1",a.toString()).apply();}
    List<JSONObject> catalogue(){List<JSONObject> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("catalogue-verified-v1","[]"));for(int i=0;i<Math.min(20,a.length());i++){JSONObject o=a.optJSONObject(i);if(o!=null&&DownloadStore.valid(o.optString("id")))list.add(o);}}catch(JSONException ignored){}return list;}
    void hideCatalogue(String id){JSONArray a=new JSONArray();for(JSONObject o:catalogue())if(!id.equals(o.optString("id")))a.put(o);prefs.edit().putString("catalogue-verified-v1",a.toString()).apply();}
    void opened(Uri uri,String title){opened(uri,title,"","");}
    void opened(Uri uri,String title,String id,String cover){opened(uri,title,id,cover,"");}
    void opened(Uri uri,String title,String id,String cover,String number){if(uri==null)return;try{JSONArray a=new JSONArray();a.put(new JSONObject().put("uri",uri.toString()).put("title",title).put("book_id",id).put("cover",cover).put("chapter_number",DownloadStore.valid(number)?number:""));for(JSONObject o:recent())if(!uri.toString().equals(o.optString("uri"))&&a.length()<30)a.put(o);prefs.edit().putString("recent",a.toString()).apply();}catch(JSONException ignored){}}
}
