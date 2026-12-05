package org.lisbook.mobile;

import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Fixed-origin stable release discovery and explicit verified APK staging. */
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
    static String latest() throws Exception{return release(metadata());}
    static JSONObject metadata() throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(API).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent","Lisbook");c.setRequestProperty("Accept","application/vnd.github+json");
        c.setUseCaches(false);
        long deadline=android.os.SystemClock.elapsedRealtime()+15000;
        try{
            int code=c.getResponseCode();if(code==404)return new JSONObject();if(code!=200)throw new java.io.IOException("HTTP "+code);
            if(c.getContentLengthLong()>262144)throw new java.io.IOException("Response too large");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(android.os.SystemClock.elapsedRealtime()>deadline||out.size()+n>262144)throw new java.io.IOException("Response limit");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }

    static final long MAX_APK=200L*1024*1024;
    static final class Asset {
        final String tag,digest,url;final long size;
        Asset(String t,String d,String u,long s){tag=t;digest=d;url=u;size=s;}
    }
    static Asset asset(JSONObject j){
        String tag=release(j);if(tag.isEmpty())return null;
        org.json.JSONArray assets=j.optJSONArray("assets");if(assets==null)return null;
        String expected=PAGE+"/download/"+tag+"/Lisbook-android.apk";
        Asset found=null;
        for(int i=0;i<assets.length();i++){JSONObject a=assets.optJSONObject(i);if(a==null||!"Lisbook-android.apk".equals(a.optString("name")))continue;
            String digest=a.optString("digest"),url=a.optString("browser_download_url");long size=a.optLong("size",-1);
            if(found!=null||!"uploaded".equals(a.optString("state"))||!digest.matches("sha256:[a-f0-9]{64}")||!expected.equals(url)||size<=0||size>MAX_APK)return null;
            found=new Asset(tag,digest.substring(7),url,size);
        }return found;
    }
    static boolean mirror(URL u){return "https".equals(u.getProtocol())&&u.getPort()==-1&&u.getUserInfo()==null&&u.getRef()==null&&"release-assets.githubusercontent.com".equals(u.getHost());}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
    static long versionCode(android.content.pm.PackageInfo p){return android.os.Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static android.content.pm.Signature[] signers(android.content.pm.PackageInfo p){
        return android.os.Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
    }
    static boolean sameSigners(android.content.pm.Signature[] a,android.content.pm.Signature[] b){
        if(a==null||b==null||a.length==0||a.length!=b.length)return false;
        return new java.util.HashSet<>(java.util.Arrays.asList(a)).equals(new java.util.HashSet<>(java.util.Arrays.asList(b)));
    }
    static void verifyPackage(android.content.Context ctx,java.io.File file,Asset a)throws Exception{
        android.content.pm.PackageManager pm=ctx.getPackageManager();int flags=android.os.Build.VERSION.SDK_INT>=28?android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES:android.content.pm.PackageManager.GET_SIGNATURES;
        android.content.pm.PackageInfo installed=pm.getPackageInfo(ctx.getPackageName(),flags),candidate=pm.getPackageArchiveInfo(file.getAbsolutePath(),flags);
        if(candidate==null||!ctx.getPackageName().equals(candidate.packageName)||!a.tag.substring(1).equals(candidate.versionName)||versionCode(candidate)<=versionCode(installed)||!sameSigners(signers(installed),signers(candidate)))throw new java.io.IOException("APK incompatible : identité, version ou signature différente");
    }
    static java.io.File stage(android.content.Context ctx,java.util.concurrent.atomic.AtomicBoolean cancel,java.util.function.LongConsumer progress)throws Exception{
        Asset a=asset(metadata());if(a==null||!newer(a.tag,BuildConfig.VERSION_NAME))throw new java.io.IOException("Aucune mise à jour compatible disponible");
        verifyManifest(a);
        java.io.File dir=new java.io.File(ctx.getCacheDir(),"updates");if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Stockage indisponible");
        if(dir.getUsableSpace()<a.size+16L*1024*1024)throw new java.io.IOException("Espace insuffisant");
        java.io.File file=java.io.File.createTempFile("update-",".apk",dir);boolean ok=false;
        HttpsURLConnection c=null;
        try{
            URL url=new URL(a.url);
            for(int redirect=0;;redirect++){
                if(cancel.get())throw new java.io.IOException("Annulé");
                c=(HttpsURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","Lisbook");c.setRequestProperty("Accept-Encoding","identity");
                int code=c.getResponseCode();if(code==200)break;
                if(code<300||code>=400||redirect>=3)throw new java.io.IOException("Téléchargement HTTP "+code);
                String location=c.getHeaderField("Location");if(location==null)throw new java.io.IOException("Redirection manquante");
                URL next=new URL(url,location);c.disconnect();c=null;if(!mirror(next))throw new java.io.IOException("Redirection non autorisée");url=next;
            }
            if(c.getContentLengthLong()>a.size)throw new java.io.IOException("Taille inattendue");
            java.security.MessageDigest hash=java.security.MessageDigest.getInstance("SHA-256");long bytes=0,deadline=android.os.SystemClock.elapsedRealtime()+600000;
            try(InputStream in=c.getInputStream();java.io.FileOutputStream out=new java.io.FileOutputStream(file)){
                byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(cancel.get()||android.os.SystemClock.elapsedRealtime()>deadline||bytes+n>a.size)throw new java.io.IOException("Transfert interrompu");out.write(b,0,n);hash.update(b,0,n);bytes+=n;progress.accept(bytes);}out.getFD().sync();
            }
            if(bytes!=a.size||!a.digest.equals(hex(hash.digest())))throw new java.io.IOException("Empreinte SHA-256 incorrecte");
            verifyPackage(ctx,file,a);if(cancel.get())throw new java.io.IOException("Annulé");ok=true;return file;
        }finally{if(c!=null)c.disconnect();if(!ok)file.delete();}
    }

    static boolean supportsVerifiedUpdates(){return android.os.Build.VERSION.SDK_INT>=33&&BuildConfig.UPDATE_ROOT_HEX.matches("[a-f0-9]{64}")&&!BuildConfig.UPDATE_ROOT_HEX.matches("0{64}");}
    static byte[] unhex(String s){
        if(s.length()%2!=0||!s.matches("[a-fA-F0-9]*"))throw new IllegalArgumentException("Invalid hex");
        byte[] b=new byte[s.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;
    }
    static boolean verifyEd25519(byte[] key,byte[] data,byte[] sig)throws Exception{
        if(key.length!=32||sig.length!=64)return false;
        byte[] der=new byte[44];System.arraycopy(unhex("302a300506032b6570032100"),0,der,0,12);System.arraycopy(key,0,der,12,32);
        java.security.PublicKey publicKey=java.security.KeyFactory.getInstance("Ed25519").generatePublic(new java.security.spec.X509EncodedKeySpec(der));
        java.security.Signature verifier=java.security.Signature.getInstance("Ed25519");verifier.initVerify(publicKey);verifier.update(data);return verifier.verify(sig);
    }
    static byte[] smallAsset(String tag,String name,int max)throws Exception{
        if(!tag.matches("v"+STABLE)||!("release-manifest.json".equals(name)||"release-manifest.sig".equals(name)))throw new java.io.IOException("Metadata path invalid");
        URL url=new URL(PAGE+"/download/"+tag+"/"+name);
        for(int i=0;i<4;i++){
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent","Lisbook");c.setRequestProperty("Accept-Encoding","identity");
            try{int code=c.getResponseCode();if(code>=300&&code<400){String next=c.getHeaderField("Location");if(next==null)throw new java.io.IOException("Missing redirect");url=new URL(url,next);if(!mirror(url))throw new java.io.IOException("Untrusted metadata redirect");continue;}
                if(code!=200||c.getContentLengthLong()>max)throw new java.io.IOException("Metadata unavailable");
                long deadline=android.os.SystemClock.elapsedRealtime()+15000;
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>max||android.os.SystemClock.elapsedRealtime()>deadline)throw new java.io.IOException("Metadata limit");out.write(b,0,n);}if(out.size()==0)throw new java.io.IOException("Empty metadata");return out.toByteArray();}
            }finally{c.disconnect();}
        }throw new java.io.IOException("Too many redirects");
    }
    static boolean manifestMatches(JSONObject j,Asset a){
        JSONObject assets=j.optJSONObject("assets"),item=assets==null?null:assets.optJSONObject("Lisbook-android.apk");
        return j.optInt("schema")==1&&"YakeDev/Lisbook".equals(j.optString("repository"))&&"stable".equals(j.optString("channel"))&&a.tag.substring(1).equals(j.optString("version"))&&j.optString("source_commit").matches("[a-f0-9]{40}")&&item!=null&&a.digest.equals(item.optString("sha256"))&&a.size==item.optLong("size",-1);
    }
    static void verifyManifest(Asset a)throws Exception{
        if(!supportsVerifiedUpdates())throw new java.io.IOException("Clé de production ou Ed25519 indisponible sur cet appareil");
        byte[] body=smallAsset(a.tag,"release-manifest.json",16384),sig=smallAsset(a.tag,"release-manifest.sig",64);
        if(!verifyEd25519(unhex(BuildConfig.UPDATE_ROOT_HEX),body,sig)||!manifestMatches(new JSONObject(new String(body,StandardCharsets.UTF_8)),a))throw new java.io.IOException("Manifeste signé incompatible");
    }
}
