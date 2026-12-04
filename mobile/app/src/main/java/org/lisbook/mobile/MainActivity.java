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
import android.view.Gravity;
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
    private MobileUi ui;
    private MobileUi.MiniPlayer mini;
    private LinearLayout shell,nav;
    private FrameLayout content;
    private ScrollView home;
    private String selected="Home";
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){mini.update(i);}};
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void library(String tab){startActivity(new Intent(this,LibraryActivity.class).putExtra("tab",tab));}
    private void route(String tab){
        if(tab.equals("Discover")){startActivity(new Intent(this,DiscoverActivity.class));return;}
        if(tab.equals("Library")||tab.equals("Listen")){library(tab);return;}
        selected=tab;home.setVisibility(tab.equals("Home")?View.VISIBLE:View.GONE);web.setVisibility(tab.equals("Home")?View.GONE:View.VISIBLE);
        if(tab.equals("Read"))web.loadUrl("https://"+HOST+"/reader.html");
        rebuildNav();
    }
    private void showWeb(String path){selected="Read";home.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);web.loadUrl("https://"+HOST+"/"+path);rebuildNav();}
    private void rebuildNav(){if(nav!=null)shell.removeView(nav);nav=ui.nav(selected,this::route);shell.addView(nav);}
    private ScrollView createHome(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=ui.column();ui.pad(body,20,22,20,24);scroll.addView(body);
        LinearLayout brand=ui.row();brand.addView(ui.tileIcon("book",MobileUi.ACCENT,36));TextView name=ui.heading("lisbook.",25);ui.pad(name,10,0,0,0);brand.addView(name,new LinearLayout.LayoutParams(0,-2,1));TextView offline=ui.text("●  LOCAL",10,MobileUi.ACCENT,true);brand.addView(offline);body.addView(brand);
        ui.gap(body,26);body.addView(ui.text("YOUR KNOWLEDGE SPACE",11,MobileUi.ACCENT,true));ui.add(body,ui.heading("Make time\nto learn.",36),8);
        TextView intro=ui.text("Books, audio and ideas. All in one private library.",15,MobileUi.MUTED,false);intro.setLineSpacing(ui.dp(3),1f);ui.add(body,intro,10);
        LinearLayout feature=ui.column();feature.setBackground(ui.shape(MobileUi.SOFT,22,0));ui.pad(feature,18,18,18,18);
        feature.addView(ui.tileIcon("audio",MobileUi.ACCENT,46));ui.add(feature,ui.heading("Your next listening session",22),15);
        ui.add(feature,ui.text("Listen to your own audiobooks, even with the screen off.",14,MobileUi.MUTED,false),8);
        ui.add(feature,ui.button("Open audio",true,()->startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Listen").putExtra("pick_audio",true))),16);ui.add(body,feature,24);
        ui.add(body,ui.heading("Explore your space",22),26);
        LinearLayout row=ui.row();row.setGravity(Gravity.TOP);ui.weight(row,ui.card("My library","Find your local files","library",()->library("Library")),0);ui.weight(row,ui.card("Read","PDF, EPUB and video","book",()->route("Read")),10);ui.add(body,row,12);
        LinearLayout row2=ui.row();row2.setGravity(Gravity.TOP);ui.weight(row2,ui.card("Discover","Free LibriVox audiobooks","folder",()->route("Discover")),0);ui.weight(row2,ui.card("Downloads","Listen offline","audio",()->startActivity(new Intent(this,DiscoverActivity.class).putExtra("downloads",true))),10);ui.add(body,row2,10);
        ui.add(body,ui.button("Saved browser audio",false,()->showWeb("library.html")),12);
        ui.add(body,ui.text("Your files stay on your device. No account required.",12,MobileUi.MUTED,false),24);
        return scroll;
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
        ui=new MobileUi(this);shell=ui.column();shell.setBackgroundColor(MobileUi.BG);setContentView(shell);
        content=new FrameLayout(this);shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        home=createHome();content.addView(home,new FrameLayout.LayoutParams(-1,-1));web.setVisibility(View.GONE);
        mini=ui.new MiniPlayer(this::control);shell.addView(mini);rebuildNav();ui.systemInsets(shell);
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
            @Override public void onPageFinished(WebView v,String url){if(url!=null&&local(Uri.parse(url)))v.evaluateJavascript("document.documentElement.classList.add(\'android-shell\')",null);}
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
        if(state!=null&&"Read".equals(state.getString("tab"))){selected="Read";home.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);rebuildNav();}
        handleIntent(getIntent());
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
    private void handleIntent(Intent intent){if(intent!=null&&java.util.Arrays.asList("Home","Read","Library","Listen","Discover").contains(intent.getStringExtra("tab")))route(intent.getStringExtra("tab"));}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",selected);web.saveState(state);super.onSaveInstanceState(state);}
    @Override protected void onPause(){super.onPause();if(!choosing){web.evaluateJavascript("document.querySelectorAll('audio,video').forEach(m=>m.pause())",null);web.onPause();}}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override public void onBackPressed(){if(!"Home".equals(selected)){if(web.canGoBack()&&web.getUrl()!=null&&!web.getUrl().endsWith("/reader.html"))web.goBack();else route("Home");}else super.onBackPressed();}
    @Override protected void onDestroy(){if(pending!=null)pending.onReceiveValue(null);web.destroy();super.onDestroy();}
}
