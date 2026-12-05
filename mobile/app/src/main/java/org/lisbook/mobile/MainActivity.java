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
    private ScrollView home;private LinearLayout recentPanel;
    private String selected="Home";
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){mini.update(i);}};
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void library(String tab){startActivity(new Intent(this,LibraryActivity.class).putExtra("tab",tab));}
    private void route(String tab){
        if(tab.equals("Discover")){startActivity(new Intent(this,DiscoverActivity.class));return;}
        if(tab.equals("Library")||tab.equals("Listen")){library(tab);return;}
        selected=tab;if(tab.equals("Home"))renderRecent();home.setVisibility(tab.equals("Home")?View.VISIBLE:View.GONE);web.setVisibility(tab.equals("Home")?View.GONE:View.VISIBLE);
        if(tab.equals("Read"))web.loadUrl("https://"+HOST+"/reader.html");
        rebuildNav();
    }
    private void showWeb(String path){selected="Read";home.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);web.loadUrl("https://"+HOST+"/"+path);rebuildNav();}
    private void rebuildNav(){if(nav!=null)shell.removeView(nav);nav=ui.nav(selected,this::route);shell.addView(nav);}
    private ScrollView createHome(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=ui.column();ui.pad(body,20,22,20,24);scroll.addView(body);
        LinearLayout brand=ui.row();brand.addView(ui.icon("brand",MobileUi.ACCENT,32));TextView name=ui.heading("lisbook.",25);ui.pad(name,10,0,0,0);brand.addView(name,new LinearLayout.LayoutParams(0,-2,1));TextView offline=ui.text("●  LOCAL",10,MobileUi.ACCENT,true);brand.addView(offline);body.addView(brand);
        ui.gap(body,20);body.addView(ui.text("YOUR KNOWLEDGE SPACE",10,MobileUi.ACCENT,true));ui.add(body,ui.heading("Find your next listen.",28),8);
        recentPanel=ui.column();ui.add(body,recentPanel,12);renderRecent();
        LinearLayout feature=ui.column();feature.setBackground(ui.shape(MobileUi.SOFT,20,0));ui.pad(feature,16,16,16,16);
        LinearLayout featureTop=ui.row();featureTop.addView(ui.tileIcon("book",MobileUi.ACCENT,44));LinearLayout words=ui.column();ui.pad(words,12,0,0,0);words.addView(ui.text("EXPLORE CATALOGUES",10,MobileUi.ACCENT,true));ui.add(words,ui.heading("Discover books",20),6);featureTop.addView(words,new LinearLayout.LayoutParams(0,-2,1));feature.addView(featureTop);
        ui.add(feature,ui.text("Audiobooks, PDF and EPUB",13,MobileUi.MUTED,false),10);
        LinearLayout explore=ui.row();ui.weight(explore,ui.button("Discover audiobooks",true,()->route("Discover")),0);ui.weight(explore,ui.button("Ebooks",false,()->startActivity(new Intent(this,EbookActivity.class))),8);ui.add(feature,explore,12);ui.add(body,feature,18);
        ui.add(body,ui.heading("Your space",20),20);
        LinearLayout row=ui.row();row.setGravity(Gravity.TOP);ui.weight(row,ui.card("My library","Your saved files","library",()->library("Library")),0);ui.weight(row,ui.card("Read & watch","PDF, EPUB, video","book",()->route("Read")),8);ui.add(body,row,10);
        LinearLayout row2=ui.row();row2.setGravity(Gravity.TOP);ui.weight(row2,ui.card("Open audio","From your device","audio",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Listen").putExtra("pick_audio",true))),0);ui.weight(row2,ui.card("Offline","Saved books","download",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Library").putExtra("offline",true))),8);ui.add(body,row2,8);
        ui.add(body,ui.button("Favorites",false,()->startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Library").putExtra("favorites",true))),10);
        ui.add(body,ui.button("Browser library",false,()->showWeb("library.html")),8);
        ui.add(body,ui.text("ANDROID "+BuildConfig.VERSION_NAME+" · "+BuildConfig.REVISION+"\n"+BuildConfig.BUILT_AT,10,MobileUi.MUTED,true),16);
        return scroll;
    }
    private void renderRecent(){
        if(recentPanel==null)return;recentPanel.removeAllViews();ReadingState history=new ReadingState(this);DownloadStore downloads=new DownloadStore(this);int shown=0;
        for(org.json.JSONObject item:history.recent()){
            Uri uri=Uri.parse(item.optString("uri"));
            if(DownloadStore.AUTHORITY.equals(uri.getAuthority())){List<String> p=uri.getPathSegments();if(p.size()!=2||!DownloadStore.valid(p.get(0))||!DownloadStore.valid(p.get(1))||!downloads.saved(p.get(0),p.get(1)))continue;}
            if(!"content".equals(uri.getScheme())&&!"https".equals(uri.getScheme()))continue;
            if(shown++==0)ui.add(recentPanel,ui.heading("Continue listening",20),6);
            String title=item.optString("title","Audiobook");LinearLayout line=ui.row();ui.pad(line,10,10,10,10);line.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));ImageView art=new ImageView(this);art.setBackground(ui.shape(MobileUi.SOFT,8,0));art.setImageResource(android.R.drawable.ic_media_play);art.setScaleType(ImageView.ScaleType.CENTER);line.addView(art,new LinearLayout.LayoutParams(ui.dp(52),ui.dp(64)));if(DownloadStore.AUTHORITY.equals(uri.getAuthority()))CoverArt.bind(this,art,uri.getPathSegments().get(0),"",false);
            LinearLayout info=ui.column();ui.pad(info,10,0,6,0);TextView label=ui.heading(title,15);label.setMaxLines(2);info.addView(label);int pos=getSharedPreferences("audio-progress",MODE_PRIVATE).getInt(uri.toString(),0);ui.add(info,ui.text(pos>0?"Resume at "+MobileUi.clock(pos):"Listen again",12,MobileUi.MUTED,false),5);line.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            line.addView(ui.iconAction("play","Resume "+title,true,()->{try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(uri).putExtra("title",title));}catch(Exception e){Toast.makeText(this,"Audio unavailable",Toast.LENGTH_SHORT).show();}}));ui.add(recentPanel,line,6);if(shown>=3)break;
        }
        DocumentStore docs=new DocumentStore(this);int read=0;
        for(String key:history.documents()){org.json.JSONObject o=docs.get(key);if(o==null)continue;if(read++==0)ui.add(recentPanel,ui.heading("Continue reading",20),16);
            LinearLayout line=ui.row();ui.pad(line,10,10,10,10);line.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));line.addView(ui.tileIcon("book",MobileUi.ACCENT,40));LinearLayout info=ui.column();ui.pad(info,10,0,6,0);TextView label=ui.heading(o.optString("title"),15);label.setMaxLines(2);info.addView(label);ui.add(info,ui.text(o.optString("kind").toUpperCase(Locale.ROOT)+" · On device",12,MobileUi.MUTED,false),4);line.addView(info,new LinearLayout.LayoutParams(0,-2,1));line.addView(ui.iconAction("book","Resume reading "+o.optString("title"),true,()->EbookActivity.open(this,key)));ui.add(recentPanel,line,6);if(read>=3)break;}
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
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){if(!local(req.getUrl()))return true;if(req.isForMainFrame()&&("/online.html".equals(req.getUrl().getPath())||"/explore.html".equals(req.getUrl().getPath()))){route("Discover");return true;}return false;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                Uri uri=req.getUrl();
                if(!local(uri)||!"GET".equals(req.getMethod()))return blocked(403);
                String path=uri.getPath();
                if(path!=null&&path.matches("/saved-ebook/[a-f0-9]{32}/(metadata|book)")){
                    String[] parts=path.split("/");DocumentStore docs=new DocumentStore(MainActivity.this);org.json.JSONObject meta=docs.get(parts[2]);if(meta==null)return blocked(404);
                    try{Map<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");
                        if(parts[3].equals("metadata"))return new WebResourceResponse("application/json","UTF-8",200,"OK",headers,new ByteArrayInputStream(meta.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                        String kind=meta.optString("kind");return new WebResourceResponse(kind.equals("pdf")?"application/pdf":"application/epub+zip",null,200,"OK",headers,new FileInputStream(docs.file(parts[2],kind)));
                    }catch(IOException e){return blocked(404);}
                }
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
    private void handleIntent(Intent intent){if(intent!=null&&DocumentStore.key(intent.getStringExtra("document_key"))&&new DocumentStore(this).get(intent.getStringExtra("document_key"))!=null){new ReadingState(this).openedDocument(intent.getStringExtra("document_key"));showWeb("reader.html?localdoc="+intent.getStringExtra("document_key"));return;}if(intent!=null&&java.util.Arrays.asList("Home","Read","Library","Listen","Discover").contains(intent.getStringExtra("tab")))route(intent.getStringExtra("tab"));}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",selected);web.saveState(state);super.onSaveInstanceState(state);}
    @Override protected void onPause(){super.onPause();if(!choosing){web.evaluateJavascript("document.querySelectorAll('audio,video').forEach(m=>m.pause())",null);web.onPause();}}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();renderRecent();}
    @Override public void onBackPressed(){if(!"Home".equals(selected)){if(web.canGoBack()&&web.getUrl()!=null&&!web.getUrl().endsWith("/reader.html"))web.goBack();else route("Home");}else super.onBackPressed();}
    @Override protected void onDestroy(){if(pending!=null)pending.onReceiveValue(null);web.destroy();super.onDestroy();}
}
