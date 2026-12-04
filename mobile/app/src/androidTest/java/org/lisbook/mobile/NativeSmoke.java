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
    @Override public void onStart(){
        Bundle result=new Bundle();Context c=getTargetContext();AtomicReference<Intent> latest=new AtomicReference<>();
        BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){latest.set(i);}};
        Activity activity=null;boolean registered=false;
        try{
            require("audio".equals(LibraryStore.kind("chapter.M4B","application/octet-stream")),"M4B classification");
            require("pdf".equals(LibraryStore.kind("notes.pdf","application/octet-stream")),"PDF classification");
            require(LibraryStore.kind("unsafe.exe","application/octet-stream")==null,"unsupported extension");
            wav(new File(c.getCacheDir(),"smoke.wav"));
            IntentFilter filter=new IntentFilter(AudioService.STATE);
            if(Build.VERSION.SDK_INT>=33)c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null);registered=true;
            activity=startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            Uri source=Uri.parse("content://org.lisbook.mobile.fixture/sample.wav");
            c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).edit().remove(source.toString()).commit();
            runOnMainSync(()->c.startForegroundService(new Intent(c,AudioService.class).setAction(AudioService.OPEN).setData(source).putExtra("title","Synthetic audio")));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&latest.get().getIntExtra("position",0)>0,"native WAV playback");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TOGGLE)));
            waitFor(()->latest.get()!=null&&"Paused".equals(latest.get().getStringExtra("state")),"pause");
            int paused=latest.get().getIntExtra("position",0);
            require(paused>0,"nonzero resume position");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TOGGLE)));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state")),"resume");
            // Background the activity, verify progress continues with the foreground service.
            getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&latest.get().getIntExtra("position",0)>paused+1000,"background progress");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.STOP)));
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state")),"stop");
            require(c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).getInt(source.toString(),0)>0,"persisted position");
            result.putString("stream","PASS: classification, real WAV, pause/resume, background progress and persistence\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("stream","FAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
        finally{c.stopService(new Intent(c,AudioService.class));if(registered)c.unregisterReceiver(receiver);if(activity!=null){Activity a=activity;runOnMainSync(a::finish);}}
    }
}
