package org.lisbook.mobile;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicReference;

public final class NativeSmoke extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void le(DataOutputStream d,int value,int bytes)throws IOException{for(int i=0;i<bytes;i++)d.writeByte(value>>(8*i));}
    private void wav(File path)throws IOException{
        int bytes=8000*2*30;
        try(DataOutputStream d=new DataOutputStream(new FileOutputStream(path))){
            d.writeBytes("RIFF");le(d,36+bytes,4);d.writeBytes("WAVEfmt ");le(d,16,4);le(d,1,2);le(d,1,2);le(d,8000,4);le(d,16000,4);le(d,2,2);le(d,16,2);d.writeBytes("data");le(d,bytes,4);d.write(new byte[bytes]);
        }
    }
    private static void waitFor(java.util.function.BooleanSupplier condition,String label)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+20000;
        while(SystemClock.elapsedRealtime()<deadline){if(condition.getAsBoolean())return;Thread.sleep(200);}
        throw new AssertionError("Timed out: "+label);
    }
    private void capture(Context c,String name)throws IOException{
        android.graphics.Bitmap bitmap=getUiAutomation().takeScreenshot();
        require(bitmap!=null,"Screenshot unavailable");
        try(FileOutputStream out=new FileOutputStream(new File(c.getCacheDir(),name+".png"))){require(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out),"Screenshot encode failed");}
        finally{bitmap.recycle();}
    }
    private boolean contains(android.view.View v,String expected){
        if(v instanceof android.widget.TextView&&((android.widget.TextView)v).getText().toString().contains(expected))return true;
        if(v.getContentDescription()!=null&&v.getContentDescription().toString().equals(expected))return true;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),expected))return true;}
        return false;
    }
    private void visibleText(Activity a,String expected){
        runOnMainSync(()->require(contains(a.getWindow().getDecorView(),expected),"Missing UI element: "+expected));
    }
    @Override public void onStart(){
        Bundle result=new Bundle();Context c=getTargetContext();AtomicReference<Intent> latest=new AtomicReference<>();
        BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){latest.set(i);}};
        Activity activity=null;boolean registered=false;
        try{
            require("audio".equals(LibraryStore.kind("chapter.M4B","application/octet-stream")),"M4B classification");
            require("pdf".equals(LibraryStore.kind("notes.pdf","application/octet-stream")),"PDF classification");
            require(LibraryStore.kind("unsafe.exe","application/octet-stream")==null,"unsupported extension");
            require("https".equals(LibriVox.audioUrl("http://archive.org/download/test/a.mp3").getScheme()),"HTTPS upgrade");
            for(String invalid:new String[]{"https://archive.org.evil.example/a.mp3","https://archive.org:8443/a.mp3","https://archive.org/a.html","file:///secret.mp3"}){
                boolean rejected=false;try{LibriVox.audioUrl(invalid);}catch(Exception e){rejected=true;}require(rejected,"reject unsafe source");
            }
            require(!DownloadStore.valid("../secret"),"reject traversal");
            require(!EbookCatalog.filename("../x.pdf")&&!EbookCatalog.id("../x"),"ebook path validation");
            org.json.JSONObject openItem=new org.json.JSONObject().put("metadata",new org.json.JSONObject().put("mediatype","texts").put("licenseurl","https://creativecommons.org/publicdomain/mark/1.0/")).put("files",new org.json.JSONArray().put(new org.json.JSONObject().put("name","sample.pdf").put("format","Text PDF").put("size",100)));
            require(EbookCatalog.choices(openItem).size()==1,"explicit public PDF");
            openItem.getJSONObject("metadata").put("access-restricted-item","true");require(EbookCatalog.choices(openItem).isEmpty(),"reject restricted ebook");
            openItem.getJSONObject("metadata").remove("access-restricted-item");openItem.getJSONObject("metadata").put("licenseurl","https://example.org/publicdomain/mark/1.0/");require(EbookCatalog.choices(openItem).isEmpty(),"reject unverified license");
            File badPdf=new File(c.getCacheDir(),"not-a-pdf");wav(badPdf);boolean invalidPdf=false;try{DocumentStore.validate(badPdf,"pdf");}catch(Exception e){invalidPdf=true;}require(invalidPdf,"reject invalid PDF signature");
            require("https".equals(CoverArt.allowed("http://librivox.org/cover.jpg").getScheme()),"artwork HTTPS upgrade");
            require(CoverArt.choose("https://librivox.org.evil.example/cover.jpg","https://archive.org/cover.jpg").equals("https://archive.org/cover.jpg"),"reject spoofed artwork host");
            require(CoverArt.choose("file:///secret","https://archive.org:8443/cover.jpg").isEmpty(),"reject unsafe artwork addresses");
            DownloadStore downloads=new DownloadStore(c);
            require("content".equals(downloads.uri("123","1").getScheme()),"private content URI");
            File fixture=downloads.folder("123","1");require(fixture.mkdirs()||fixture.isDirectory(),"download fixture directory");
            wav(downloads.audio("123","1"));
            try(FileOutputStream out=new FileOutputStream(new File(fixture,"metadata.json"))){out.write("{\"book\":\"123\",\"number\":\"1\",\"bookTitle\":\"Offline regression book\",\"title\":\"Chapter one\",\"author\":\"Test author\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            require(new DownloadStore(c).list().stream().anyMatch(o->"123".equals(o.optString("book"))),"saved chapter survives store recreation");
            ReadingState reading=new ReadingState(c);if(reading.favorite("book:123"))reading.toggle("book:123");require(reading.toggle("book:123"),"favorite added");require(new ReadingState(c).favorite("book:123"),"favorite persists");
            wav(new File(c.getCacheDir(),"smoke.wav"));
            IntentFilter filter=new IntentFilter(AudioService.STATE);
            if(Build.VERSION.SDK_INT>=33)c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null);registered=true;
            activity=startActivitySync(new Intent(c,MainActivity.class).putExtra("ui_test_no_network",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            visibleText(activity,"Lire, écouter");visibleText(activity,"Explorer le catalogue");visibleText(activity,"Home, selected");Thread.sleep(500);capture(c,"mobile-home");
            Activity lib=startActivitySync(new Intent(c,LibraryActivity.class).putExtra("tab","Library").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            visibleText(lib,"Ma bibliothèque");visibleText(lib,"Library, selected");Thread.sleep(1200);visibleText(lib,"Offline regression book");capture(c,"mobile-library");runOnMainSync(lib::finish);waitForIdleSync();Thread.sleep(400);
            Activity discover=startActivitySync(new Intent(c,DiscoverActivity.class).putExtra("ui_test_no_network",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            visibleText(discover,"Discover, selected");visibleText(discover,"Free audiobooks");Thread.sleep(300);capture(c,"mobile-discover");runOnMainSync(discover::finish);waitForIdleSync();Thread.sleep(400);
            Activity saved=startActivitySync(new Intent(c,LibraryActivity.class).putExtra("offline",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();visibleText(saved,"Offline regression book");runOnMainSync(saved::finish);waitForIdleSync();
            Activity fav=startActivitySync(new Intent(c,LibraryActivity.class).putExtra("favorites",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();visibleText(fav,"Offline regression book");runOnMainSync(fav::finish);waitForIdleSync();
            Uri source=Uri.parse("content://org.lisbook.mobile.fixture/sample.wav");
            c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).edit().remove(source.toString()).commit();
            runOnMainSync(()->c.startForegroundService(new Intent(c,AudioService.class).setAction(AudioService.OPEN).setData(source).putExtra("title","Synthetic audio")));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&latest.get().getIntExtra("position",0)>0,"native WAV playback");
            Thread.sleep(400);capture(c,"mobile-now-playing");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TOGGLE)));
            waitFor(()->latest.get()!=null&&"Paused".equals(latest.get().getStringExtra("state")),"pause");
            int paused=latest.get().getIntExtra("position",0);
            require(paused>0,"nonzero resume position");
            require(AudioService.validSpeed(1.25f)&&!AudioService.validSpeed(Float.NaN),"speed allowlist");
            Activity playerScreen=startActivitySync(new Intent(c,PlayerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();visibleText(playerScreen,"lisbook.");visibleText(playerScreen,"Minuterie");Thread.sleep(350);capture(c,"mobile-full-player");runOnMainSync(playerScreen::finish);waitForIdleSync();
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.SPEED).putExtra("speed",1.25f)));
            waitFor(()->latest.get()!=null&&latest.get().getFloatExtra("speed",0)==1.25f&&"Paused".equals(latest.get().getStringExtra("state")),"speed change while paused");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TIMER).putExtra("minutes",15)));
            waitFor(()->latest.get()!=null&&latest.get().getLongExtra("sleep_remaining",0)>0,"sleep timer armed");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TIMER).putExtra("minutes",0)));
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TOGGLE)));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state")),"resume");
            // Background the activity, verify progress continues with the foreground service.
            getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&latest.get().getIntExtra("position",0)>paused+1000,"background progress");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.STOP)));
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state")),"stop");
            require(c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).getInt(source.toString(),0)>0,"persisted position");require(new ReadingState(c).recent().stream().anyMatch(o->source.toString().equals(o.optString("uri"))),"recent playback persists");downloads.remove("123","1");
            result.putString("stream","PASS: classification, real WAV, pause/resume, background progress and persistence\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("stream","FAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
        finally{c.stopService(new Intent(c,AudioService.class));if(registered)c.unregisterReceiver(receiver);if(activity!=null){Activity a=activity;runOnMainSync(a::finish);}}
    }
}
