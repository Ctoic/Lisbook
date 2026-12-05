package org.lisbook.mobile;

import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Read-only stable release discovery. Never downloads or launches an APK. */
final class UpdateCheck {
    static final String PAGE="https://github.com/YakeDev/Lisbook/releases";
    private static final String API="https://api.github.com/repos/YakeDev/Lisbook/releases/latest";
    private static final String STABLE="(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})";
    static String release(JSONObject j){
        if(!j.has("draft")||!j.has("prerelease")||j.optBoolean("draft",true)||j.optBoolean("prerelease",true))return "";
        String tag=j.optString("tag_name","");
        return tag.matches("v"+STABLE)?tag:"";
    }
    static boolean newer(String tag,String current){
        if(!tag.matches("v"+STABLE)||!current.matches(STABLE+"(-rc\\.[1-9][0-9]{0,8})?"))return false;
        String[] a=tag.substring(1).split("\\."),b=current.split("-")[0].split("\\.");
        for(int i=0;i<3;i++){int x=Integer.parseInt(a[i]),y=Integer.parseInt(b[i]);if(x!=y)return x>y;}
        return current.contains("-rc.");
    }
    static String latest() throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(API).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent","Lisbook");c.setRequestProperty("Accept","application/vnd.github+json");
        c.setUseCaches(false);
        long deadline=android.os.SystemClock.elapsedRealtime()+15000;
        try{
            int code=c.getResponseCode();if(code==404)return "";if(code!=200)throw new java.io.IOException("HTTP "+code);
            if(c.getContentLengthLong()>262144)throw new java.io.IOException("Response too large");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(android.os.SystemClock.elapsedRealtime()>deadline||out.size()+n>262144)throw new java.io.IOException("Response limit");out.write(b,0,n);}
                return release(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)));
            }
        }finally{c.disconnect();}
    }
}
