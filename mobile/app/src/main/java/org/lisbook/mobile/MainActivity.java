package org.lisbook.mobile;

import android.app.Activity;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final String HOST="appassets.androidplatform.net";
    private static final String START="https://"+HOST+"/index.html";
    private static final int PICK=41;
    private WebView web;
    private ValueCallback<Uri[]> pending;
    private boolean choosing=false;
    private LinearLayout mini;
    private TextView now;
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        String state=i.getStringExtra("state"),title=i.getStringExtra("title");
        mini.setVisibility("Stopped".equals(state)?View.GONE:View.VISIBLE);
        int seconds=Math.max(0,i.getIntExtra("position",0)/1000);
        now.setText((title==null?"Lisbook":title)+" · "+state+" · "+String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60));
    }};
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private Button playbackButton(String text,String action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextColor(Color.rgb(143,209,79));b.setBackgroundColor(Color.rgb(25,33,29));b.setMinHeight(Math.round(48*getResources().getDisplayMetrics().density));b.setOnClickListener(v->control(action));return b;
    }
    private static boolean local(Uri u){
        return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null;
    }
    private static String mime(String p){
        if(p.endsWith(".html"))return "text/html";
        if(p.endsWith(".js")||p.endsWith(".mjs"))return "application/javascript";
        if(p.endsWith(".css"))return "text/css";
        if(p.endsWith(".json"))return "application/json";
        if(p.endsWith(".webmanifest"))return "application/manifest+json";
        if(p.endsWith(".png"))return "image/png";
        return "text/plain";
    }
    private WebResourceResponse blocked(int code){
        return new WebResourceResponse("text/plain","UTF-8",code,code==404?"Not Found":"Forbidden",Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0]));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(16,21,19));getWindow().setNavigationBarColor(Color.rgb(16,21,19));
        web=new WebView(this);web.setBackgroundColor(Color.rgb(16,21,19));
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(Color.rgb(16,21,19));setContentView(shell);
        shell.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        mini=new LinearLayout(this);mini.setOrientation(LinearLayout.VERTICAL);mini.setBackgroundColor(Color.rgb(25,33,29));mini.setVisibility(View.GONE);
        now=new TextView(this);now.setTextColor(Color.rgb(243,245,238));now.setMaxLines(2);now.setPadding(12,8,12,0);mini.addView(now);
        LinearLayout controls=new LinearLayout(this);
        for(String[] item:new String[][]{{"−15s",AudioService.BACK},{"Play / Pause",AudioService.TOGGLE},{"+30s",AudioService.FORWARD},{"Stop",AudioService.STOP}})controls.addView(playbackButton(item[0],item[1]),new LinearLayout.LayoutParams(0,-2,1));
        mini.addView(controls);shell.addView(mini);
        LinearLayout nav=new LinearLayout(this);
        String[] labels={"Home","Library","Listen","Read"};
        for(int i=0;i<labels.length;i++){final int index=i;Button b=new Button(this);b.setAllCaps(false);b.setText(labels[i]);b.setTextColor(Color.rgb(143,209,79));b.setBackgroundColor(Color.rgb(25,33,29));b.setMinHeight(Math.round(48*getResources().getDisplayMetrics().density));b.setOnClickListener(v->{if(index==1||index==2)startActivity(new Intent(this,LibraryActivity.class));else web.loadUrl(index==0?START:"https://"+HOST+"/reader.html");});nav.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
        shell.addView(nav);
        // Android 15 edge-to-edge: avoid system-bar overlap.
        shell.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        shell.requestApplyInsets();
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0);
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setUserAgentString(s.getUserAgentString()+" LisbookAndroid/1.0");
        CookieManager.getInstance().setAcceptCookie(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return !local(req.getUrl());}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                Uri uri=req.getUrl();
                if(!local(uri)||!"GET".equals(req.getMethod()))return blocked(403);
                String path=uri.getPath();
                if(path==null||!path.startsWith("/"))return blocked(404);
                path=path.substring(1);if(path.isEmpty())path="index.html";
                if(!path.matches("[A-Za-z0-9_./-]+")||Arrays.stream(path.split("/",-1)).anyMatch(x->x.isEmpty()||x.equals(".")||x.equals("..")))return blocked(403);
                try{
                    InputStream content=getAssets().open("web/"+path);
                    Map<String,String> headers=new HashMap<>();headers.put("X-Content-Type-Options","nosniff");headers.put("Referrer-Policy","no-referrer");headers.put("Cache-Control","no-store");
                    return new WebResourceResponse(mime(path),path.endsWith(".png")?null:"UTF-8",200,"OK",headers,content);
                }catch(IOException e){return blocked(404);}
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(pending!=null)pending.onReceiveValue(null);
                pending=callback;choosing=true;
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*","application/pdf","application/epub+zip","application/octet-stream"});
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try{startActivityForResult(intent,PICK);}catch(Exception e){pending=null;choosing=false;callback.onReceiveValue(null);}
                return true;
            }
        });
        if(state==null||web.restoreState(state)==null)web.loadUrl(START);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK)return;choosing=false;
        ValueCallback<Uri[]> callback=pending;pending=null;if(callback==null)return;
        List<Uri> uris=new ArrayList<>();
        if(result==RESULT_OK&&data!=null){
            if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null&&"content".equals(u.getScheme()))uris.add(u);}}
            else if(data.getData()!=null&&"content".equals(data.getData().getScheme()))uris.add(data.getData());
        }
        callback.onReceiveValue(uris.isEmpty()?null:uris.toArray(new Uri[0]));
    }
    @Override protected void onStart(){super.onStart();IntentFilter f=new IntentFilter(AudioService.STATE);if(android.os.Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);control(AudioService.STATE);}
    @Override protected void onStop(){unregisterReceiver(updates);super.onStop();}
    @Override protected void onSaveInstanceState(Bundle state){web.saveState(state);super.onSaveInstanceState(state);}
    @Override protected void onPause(){super.onPause();if(!choosing){web.evaluateJavascript("document.querySelectorAll('audio,video').forEach(m=>m.pause())",null);web.onPause();}}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){if(pending!=null)pending.onReceiveValue(null);web.destroy();super.onDestroy();}
}
