package org.lisbook.mobile;

import android.content.*;
import android.net.Uri;
import org.json.*;
import java.util.*;

/** Private, bounded history and favorites; no network or shared-storage access. */
final class ReadingState {
    private final SharedPreferences prefs;
    ReadingState(Context c){prefs=c.getApplicationContext().getSharedPreferences("reading-state",Context.MODE_PRIVATE);}
    static String key(Uri uri){if(uri!=null&&DownloadStore.AUTHORITY.equals(uri.getAuthority())&&uri.getPathSegments().size()==2)return "book:"+uri.getPathSegments().get(0);return uri==null?"":uri.toString();}
    boolean favorite(String key){return prefs.getStringSet("favorites",Collections.emptySet()).contains(key);}
    synchronized boolean toggle(String key){Set<String> keys=new HashSet<>(prefs.getStringSet("favorites",Collections.emptySet()));boolean on=!keys.remove(key);if(on)keys.add(key);prefs.edit().putStringSet("favorites",keys).apply();return on;}
    List<JSONObject> recent(){List<JSONObject> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("recent","[]"));for(int i=0;i<Math.min(a.length(),30);i++){JSONObject o=a.optJSONObject(i);if(o!=null)list.add(o);}}catch(JSONException ignored){}return list;}
    List<String> documents(){List<String> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("documents","[]"));for(int i=0;i<Math.min(a.length(),30);i++)if(DocumentStore.key(a.optString(i)))list.add(a.optString(i));}catch(JSONException ignored){}return list;}
    void openedDocument(String key){if(!DocumentStore.key(key))return;JSONArray a=new JSONArray();a.put(key);for(String k:documents())if(!k.equals(key)&&a.length()<30)a.put(k);prefs.edit().putString("documents",a.toString()).apply();}
    void opened(Uri uri,String title){if(uri==null)return;try{JSONArray a=new JSONArray();a.put(new JSONObject().put("uri",uri.toString()).put("title",title));for(JSONObject o:recent())if(!uri.toString().equals(o.optString("uri"))&&a.length()<30)a.put(o);prefs.edit().putString("recent",a.toString()).apply();}catch(JSONException ignored){}}
}
